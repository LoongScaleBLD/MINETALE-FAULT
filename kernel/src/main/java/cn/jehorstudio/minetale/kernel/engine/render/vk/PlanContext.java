package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.RenderOptions;
import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;
import cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings;
import cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan;
import cn.jehorstudio.minetale.kernel.engine.vulkan.FrameRing.FrameSlot;
import cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary;

import cn.jehorstudio.minetale.kernel.engine.render.vk.pass.RayTracingPass;

import java.util.List;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtResources.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary.*;
import static org.lwjgl.vulkan.VK13.*;

/** 帧内计划和资源视图。步骤按着色器实际使用的绑定填写资源。 */
public final class PlanContext {
    public final FramePlan plan = new FramePlan();
    public final PreparedFrame frame;
    public final FrameSlot slot;
    public final PipelineLibrary pipelines;
    public final RenderOptions options;
    public final ScreenImages screen;
    public final LightingImages lighting;
    public final Tables tables;
    private final RayTracingPass tracing;

    public record Shadows(TraceStorage trace) {}
    public record IndirectLight(int size, ImageView volume) {}
    public record SurfaceInputs(GBuffer geometry, Shadows shadows, IndirectLight indirect) {}
    public record DispatchPair(BufferSlice regular, BufferSlice fallback) {}

    PlanContext(PreparedFrame frame, FrameSlot slot, PipelineLibrary pipelines, RayTracingPass tracing) {
        this.tracing = tracing;
        this.frame = frame;
        this.slot = slot;
        this.pipelines = pipelines;
        options = frame.config().options();
        screen = frame.screen();
        lighting = frame.lighting();
        tables = frame.tables();
    }

    public static ShaderKey shader(String name) { return new ShaderKey("/assets/dt_engine/vulkan/", name); }
    public static BindingKey step(int number) { return new BindingKey(1, number); }
    public static Groups groups(Extent extent) {
        return new Groups(Math.ceilDiv(extent.width(), 8), Math.ceilDiv(extent.height(), 8), 1);
    }
    public static Extent extent(ImageView view) { return new Extent(view.width(), view.height()); }

    public KernelCall kernel(String name, PushData data) {
        var key = shader(name);
        if (tracing != null) {
            var variant = shader(name + "+RAY_QUERY");
            if (pipelines.contains(variant)) key = variant;
        }
        var pipeline = pipelines.compute(key);
        return new KernelCall(pipeline, bindings(pipeline.layout(), false), data);
    }

    public Bindings bindings(PipelineLayout layout, boolean buildGeometry) {
        var b = new Bindings(layout);
        var scene = frame.buffers();
        var access = buildGeometry ? READ_WRITE : READ;
        for (var item : layout.bindings()) {
            var key = item.key();
            if (key.set() != 0) continue;
            switch (key.binding()) {
                case 0 -> b.uniform(key, scene.camera().slice());
                case 1 -> b.storage(key, scene.world().instances().slice(), access);
                case 17 -> b.storage(key, scene.world().nodes().slice(), access);
                case 18 -> b.acceleration(key, tracing.tlas());
                case 2 -> b.storage(key, scene.world().inverses().slice(), access);
                case 4 -> b.storage(key, scene.models().slice(), READ);
                case 5 -> b.storage(key, scene.lights().slice(), READ);
                case 6 -> b.storage(key, scene.boxes().slice(), READ);
                case 7 -> b.storage(key, scene.actors().slice(), READ);
                case 8 -> b.sampled(key, tables.albedo(), tables.atlas());
                case 9 -> b.sampled(key, tables.normal(), tables.atlas());
                case 10 -> b.sampled(key, tables.pbr(), tables.atlas());
                case 11 -> b.sampled(key, tables.matrix(), tables.linear());
                case 12 -> b.sampled(key, tables.amplitude(), tables.linear());
                case 15 -> b.sampled(key, tables.smaaArea(), tables.linear());
                case 16 -> b.sampled(key, tables.smaaSearch(), tables.linear());
                default -> throw new IllegalArgumentException("未知场景绑定 " + key);
            }
        }
        return b;
    }

    public void geometry(Bindings b, GBuffer g) {
        b.sampled(step(1), g.albedo(), tables.nearest());
        b.sampled(step(2), g.normal(), tables.nearest());
        b.sampled(step(4), g.depth(), tables.nearest());
        b.sampled(step(7), g.geometric(), tables.nearest());
    }

    public void surface(Bindings b, SurfaceInputs inputs, boolean writeTiles) {
        geometry(b, inputs.geometry);
        b.sampled(step(12), inputs.indirect.volume, tables.linear());
        b.storage(step(24), inputs.shadows.trace.buffer().slice(), writeTiles ? READ_WRITE : READ);
    }

    public PushData grid() {
        var layout = frame.trace().layout();
        return new PushData(layout.faceSize(), layout.shadowLights());
    }

    public PushData shading(boolean primary) {
        var layout = frame.trace().layout();
        int stride = PushData.bits(screen.stride());
        int size = options.radiosity() && frame.scene().actors().count() > 0 ? RADIOSITY_SIZE : 0;
        if (primary && options.dtaa()) {
            return new PushData(layout.faceSize(), layout.shadowLights(), stride, size,
                    frame.scene().fog().enabled() ? 1 : 0, PushData.bits(1));
        }
        return new PushData(layout.faceSize(), layout.shadowLights(), stride, size);
    }

    public static ColorAttachment attachment(ImageView view, int load) {
        return new ColorAttachment(view, load, VK_ATTACHMENT_STORE_OP_STORE, 0, 0, 0, 0);
    }

    public GraphicsPipeline fullscreen(String fragment, ImageView output) {
        return pipelines.graphics(new GraphicsKey(shader("fullscreen.vert"), shader(fragment),
                new AttachmentFormats(List.of(output.format()), VK_FORMAT_UNDEFINED), VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST,
                new RasterState(VK_CULL_MODE_NONE, VK_FRONT_FACE_CLOCKWISE, 0, 0),
                new DepthStencilState(false, false, VK_COMPARE_OP_ALWAYS, false, VK_COMPARE_OP_ALWAYS, VK_STENCIL_OP_KEEP, 0),
                new ColorState(15), VK_SAMPLE_COUNT_1_BIT));
    }

    public void fullscreen(String label, GraphicsPipeline pipeline, Bindings bindings, PushData data, ImageView output) {
        var draws = new DrawList();
        draws.add(new Draw(pipeline, bindings, data, 3, 1, 0, 0));
        plan.graphics(label, new RenderingInfo(new Extent2D(output.width(), output.height()),
                List.of(attachment(output, VK_ATTACHMENT_LOAD_OP_DONT_CARE)), null), draws);
    }
}
