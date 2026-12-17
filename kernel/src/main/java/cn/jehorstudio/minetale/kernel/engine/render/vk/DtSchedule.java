package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.vk.pass.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanDevice;
import cn.jehorstudio.minetale.kernel.engine.vulkan.FrameDiagnostics.CapturePoint;
import cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan;
import cn.jehorstudio.minetale.kernel.engine.vulkan.FrameRing.FrameSlot;
import cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Objects;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtResources.*;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static org.lwjgl.vulkan.VK13.*;

/** 单帧生成一份线性计划
 * <p>各阶段的资源访问在追加命令时随绑定传递*/
public final class DtSchedule implements AutoCloseable {
    private final PipelineLibrary pipelines;
    private final LbvhPass lbvh = new LbvhPass();
    private final RadiosityPass radiosity = new RadiosityPass();
    private final GeometryPass geometry = new GeometryPass();
    private final ShadowPass shadow = new ShadowPass();
    private final SmaaPass smaa = new SmaaPass();
    private final SurfacePass surface = new SurfacePass();
    private final FogPass fogPass = new FogPass();
    private final OutputPass output = new OutputPass();

    private final RayTracingPass tracing;

    public DtSchedule(VulkanDevice device, DtDeviceValidator.DtRenderPlan config) {
        pipelines = device.pipelines();
        tracing = config.rayQuery() ? new RayTracingPass(device) : null;
    }

    public void commit(PreparedFrame frame) {
        if (tracing != null) tracing.commit(frame.scene());
    }

    @Override
    public void close() {
        if (tracing != null) tracing.close();
    }

    private void buildWorld(PlanContext p) {
        var scene = p.frame.scene();
        int count = scene.actors().instances();
        var pipeline = pipelines.compute(shader("geometry/world.comp"));
        p.plan.fill("World.clear", p.frame.buffers().world().instances().slice(28, 4), 0);
        for (int stage = 0; stage < 2; ++stage) {
            int groups = stage == 0 ? Math.max(1, Math.ceilDiv(count, 128)) : 1;
            int x = Math.min(65535, groups);
            var data = new PushData(count, scene.geometry().boxCount(), stage);
            p.plan.compute(stage == 0 ? "World.instances" : "World.bounds",
                    new KernelCall(pipeline, p.bindings(pipeline.layout(), true), data),
                    new Groups(x, Math.ceilDiv(groups, x), 1));
        }
    }

    public FramePlan plan(PreparedFrame frame, CaptureRequest capture, FrameSlot slot) {
        var p = new PlanContext(frame, slot, pipelines, tracing);
        var delta = frame.delta();
        upload(p, delta);
        if (delta.spatial()) buildWorld(p);
        if (tracing != null) tracing.build(p);
        else if (delta.spatial()) lbvh.build(p);
        var indirect = radiosity.update(p, delta);
        var g = geometry.rasterize(p, frame.scene().batches());
        var shadows = shadow.update(p, delta);
        var inputs = new SurfaceInputs(g, shadows, indirect);
        if (!capture.points().isEmpty()) {
            if (tracing == null) capture(p, capture, "bvh", frame.buffers().world().nodes().slice(0, 16 + Math.max(1, frame.scene().actors().instances() * 2L - 1) * 48));
            capture(p, capture, "trace", shadows.trace().buffer().slice(0, 32));
            capture(p, capture, "albedo", g.albedo());
            capture(p, capture, "normal", g.normal());
            capture(p, capture, "depth", g.depth());
            capture(p, capture, "faceEdges", g.faceEdges());
            if (indirect.size() != 0) capture(p, capture, "radiosity", indirect.volume());
        }
        if (tracing == null && p.options.trace()) lbvh.reflectionBounds(p, g);
        var reflection = surface.reflect(p, inputs);
        if (reflection != null && p.options.smaa()) reflection = smaa.filterReflection(p, reflection);
        // 解析反射要先对各个采样点合成雾并做色调映射，最后再按覆盖率积分
        var fog = fogPass.integrate(p, inputs, frame.scene().fog());
        var primary = surface.primary(p, inputs, reflection);
        var target = frame.output();
        p.plan.acquireExternal(target.color(), target.sync());
        if (p.options.dtaa()) {
            output.dtaa(p, primary, target.color());
        } else {
            output.compose(p, primary, fog, p.options.smaa() ? p.screen.composed() : target.color());
            if (p.options.smaa()) smaa.filterMain(p, p.screen.composed(), target.color());
        }
        if (!capture.points().isEmpty()) {
            if (reflection != null) capture(p, capture, "reflection", reflection);
            capture(p, capture, "reflectionFace", p.screen.reflectionFace());
            capture(p, capture, "primary", primary);
            if (p.screen.composed() != null) capture(p, capture, "composed", p.screen.composed());
            if (frame.scene().fog().enabled()) capture(p, capture, "fog", fog);
            capture(p, capture, "output", target.color());
        }
        p.plan.releaseExternal(target.color(), target.sync());
        return p.plan;
    }

    private void upload(PlanContext p, SceneDelta delta) {
        var scene = p.frame.scene();
        var buffers = p.frame.buffers();
        upload(p, "camera", scene.camera().bytes(), buffers.camera());
        if (delta.geometry()) {
            upload(p, "boxes", scene.geometry().boxes(), buffers.boxes());
            upload(p, "models", scene.geometry().models(), buffers.models());
        }
        if (delta.actors()) upload(p, "actors", scene.actors().bytes(), buffers.actors());
        if (delta.lights()) upload(p, "lights", scene.lights().bytes(), buffers.lights());
        if (delta.atlas()) {
            var atlas = scene.assets().atlas();
            for (int level = 0; level < atlas.levels().size(); ++level) {
                var m = atlas.levels().get(level);
                pixels(p, "albedo", p.tables.albedo(), level, m.albedo(), 4);
                pixels(p, "normal", p.tables.normal(), level, m.normal(), 4);
                pixels(p, "pbr", p.tables.pbr(), level, m.pbr(), 4);
            }
            if (p.options.smaa()) {
                pixels(p, "area", p.tables.smaaArea(), 0, lookup("area"), 2);
                pixels(p, "search", p.tables.smaaSearch(), 0, lookup("search"), 1);
            }
            var irradiance = p.lighting.irradiance();
            if ((irradiance.image().desc.usage() & VK_IMAGE_USAGE_TRANSFER_DST_BIT) != 0) {
                upload(p, "empty", ByteBuffer.allocate(8), irradiance, 0);
            }
        }
        if (delta.ltc()) {
            upload(p, "matrix", ltc("matrix"), p.tables.matrix(), 0);
            upload(p, "amplitude", ltc("amplitude"), p.tables.amplitude(), 0);
        }
    }

    private static void upload(PlanContext p, String label, ByteBuffer bytes, Buffer buffer) {
        if (!bytes.hasRemaining()) return;
        p.slot.diagnostics.name(buffer, label);
        p.plan.upload("Upload." + label, p.slot.transfers.stage(bytes, 16), buffer.slice(0, bytes.remaining()));
    }

    private static void upload(PlanContext p, String label, ByteBuffer bytes, ImageView image, int level) {
        if (level == 0) p.slot.diagnostics.name(image.image(), label);
        p.plan.upload("Upload." + label, p.slot.transfers.stage(bytes, 16), new ImageRegion(image, level));
    }

    private static BufferedImage lookup(String name) {
        try (var stream = DtSchedule.class.getResourceAsStream("/assets/dt_engine/render/smaa/" + name + ".png")) {
            return ImageIO.read(Objects.requireNonNull(stream));
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }

    private static ByteBuffer ltc(String name) {
        try (var stream = DtSchedule.class.getResourceAsStream("/assets/dt_engine/render/surface_shading/ltc/" + name + ".rgba16f")) {
            var bytes = Objects.requireNonNull(stream).readAllBytes();
            if (bytes.length != 64 * 64 * 8) throw new IllegalStateException("LTC 数据长度错误");
            return ByteBuffer.wrap(bytes);
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }

    private static void pixels(PlanContext p, String name, ImageView image, int level, BufferedImage src, int channels) {
        int width = src.getWidth(), height = src.getHeight();
        if (Math.max(1, image.width() >> level) != width || Math.max(1, image.height() >> level) != height) {
            throw new IllegalArgumentException("图像尺寸不符 " + name);
        }
        var out = ByteBuffer.allocate(Math.multiplyExact(Math.multiplyExact(width, height), channels));
        int[] row = new int[width];
        for (int y = height - 1; y >= 0; --y) {
            src.getRGB(0, y, width, 1, row, 0, width);
            for (int argb : row) {
                out.put((byte) (argb >>> 16));
                if (channels >= 2) out.put((byte) (argb >>> 8));
                if (channels == 4) out.put((byte) argb).put((byte) (argb >>> 24));
            }
        }
        upload(p, name, out.flip(), image, level);
    }

    private static void capture(PlanContext p, CaptureRequest request, String name, ImageView view) {
        if (view == null || !request.points().contains(name)) return;
        if ((view.image().desc.usage() & VK_IMAGE_USAGE_TRANSFER_SRC_BIT) == 0) throw new IllegalArgumentException("该图像不允许回读");
        long bytes = (long) view.width() * view.height() * view.depth() * view.image().desc.layers() * switch (view.format()) {
            case VK_FORMAT_R32G32B32A32_SFLOAT -> 16;
            case VK_FORMAT_R16G16B16A16_SFLOAT, VK_FORMAT_R32G32_UINT -> 8;
            default -> 4;
        };
        p.slot.diagnostics.capture(p.plan, point(request, name, bytes), new CopySource(new ImageRegion(view, 0)));
    }

    private static void capture(PlanContext p, CaptureRequest request, String name, BufferSlice slice) {
        if (request.points().contains(name)) p.slot.diagnostics.capture(p.plan, point(request, name, slice.bytes()), new CopySource(slice));
    }

    private static CapturePoint point(CaptureRequest request, String name, long bytes) {
        return new CapturePoint(name, bytes, data -> {
            var copy = new byte[data.remaining()];
            data.get(copy);
            request.consumer().accept(name, copy);
        });
    }
}
