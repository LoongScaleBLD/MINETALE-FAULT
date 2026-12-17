package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;
import cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory;

import java.util.*;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtDeviceValidator.*;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.OutputPool.OutputLease;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.ScenePacker.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static org.lwjgl.vulkan.VK13.*;

/** DT 资源和内容版本 */
public final class DtResources implements AutoCloseable {
    public static final int RADIOSITY_SIZE = 16;
    private static final int STORAGE = VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
    private static final int COLOR = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
    private static final int TABLE = VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
    private static final int SSBO = VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT;

    public record WorldGeometry(Buffer instances, Buffer inverses, Buffer nodes, Buffer workspace) {}
    public record SceneBuffers(Buffer camera, Buffer models, Buffer boxes, Buffer actors, Buffer lights,
                               WorldGeometry world, Buffer patches, Buffer cells) {}
    public record TraceStorage(Buffer buffer, TraceLayout layout) {
        public BufferSlice command(int index) {
            var range = layout.command(index);
            return buffer.slice(range.offset(), range.bytes());
        }
    }

    // 三个半浮点颜色附件的第四分量依次保存粗糙度、金属度、自发光；深度为零表示背景
    public record GBuffer(ImageView albedo, ImageView normal, ImageView depth, ImageView geometric,
                          ImageView faceEdges, ImageView tests) {}
    public record SmaaImages(ImageView edges, ImageView weights) {}
    public record ScreenImages(Extent extent, float stride, GBuffer geometry, ImageView primary, ImageView reflection, ImageView reflectionFace,
                               SmaaImages mainAA, SmaaImages reflectionAA, ImageView filteredReflection, ImageView composed) {}
    public record LightingImages(ImageView irradiance, ImageView fogSamples, ImageView fog) {}
    public record Tables(ImageView albedo, ImageView normal, ImageView pbr, ImageView matrix, ImageView amplitude,
                         ImageView smaaArea, ImageView smaaSearch,
                         Sampler nearest, Sampler linear, Sampler atlas) {}
    record SceneSizes(int models, int boxes, int actors, int lights, int instances) {}
    record ResourceNeeds(SceneSizes sizes, TraceLayout trace) {}
    public record SceneDelta(boolean geometry, boolean actors, boolean lights, boolean trace,
                             boolean atlas, boolean ltc, boolean spatial) {
        public boolean rebuild() { return geometry || actors; }
        public boolean relight() { return rebuild() || lights; }
    }
    public record PreparedFrame(PackedScene scene, DtRenderPlan config, OutputLease output, SceneDelta delta,
                                SceneBuffers buffers, TraceStorage trace, ScreenImages screen, LightingImages lighting,
                                Tables tables) {}

    private final DtRenderPlan config;
    private final GpuMemory memory;
    private final Set<GpuResource> references = new HashSet<>();
    private final List<GpuResource> created = new ArrayList<>(), replaced = new ArrayList<>();
    private PreparedFrame active, pending;
    // 在档位边界保留最多八次提交的容量，频繁开关灯时复用同一档。取消帧不消耗余量
    private static final int SHADOW_RESERVE_SUBMISSIONS = 8;
    private int reservedSubmissions;

    public DtResources(DtRenderPlan config, GpuMemory memory) {
        this.config = config;
        this.memory = memory;
    }

    public PreparedFrame prepare(PackedScene scene, OutputLease output) {
        if (pending != null) throw new IllegalStateException("上一份资源尚未提交或取消");
        var extent = scene.extent();
        if (output.color().width() != extent.width() || output.color().height() != extent.height() ||
                output.color().format() != config.formats().output()) throw new IllegalArgumentException("输出图与帧不匹配");
        var needs = requirements(scene, extent);
        var delta = compare(scene, active == null ? null : active.scene);
        try {
            var buffers = ensureScene(needs.sizes);
            var trace = ensureTrace(needs.trace);
            var screen = ensureScreen(extent);
            var lighting = ensureLighting(scene);
            var tables = ensureTables(scene);
            // 同一缓冲可以跨档复用，格边长或层数变化会移动格索引和引用区
            boolean volumeChanged = active == null || trace.buffer != active.trace.buffer
                    || trace.layout.faceSize() != active.trace.layout.faceSize()
                    || trace.layout.shadowLights() != active.trace.layout.shadowLights();
            delta = new SceneDelta(delta.geometry, delta.actors, delta.lights, delta.trace || volumeChanged,
                    delta.atlas, tables.matrix != null && (active == null || active.tables.matrix == null), delta.spatial);
            pending = new PreparedFrame(scene, config, output, delta, buffers, trace, screen, lighting, tables);
            return pending;
        } catch (Throwable error) {
            cancelAllocations();
            throw error;
        }
    }

    private SceneDelta compare(PackedScene scene, PackedScene old) {
        if (old == null) return new SceneDelta(true, true, true, true, true, false, true);
        if (scene.assets().atlas() != old.assets().atlas()) throw new IllegalArgumentException("图集与渲染会话不匹配");
        boolean geometry = old.geometry() != scene.geometry() &&
                (!old.geometry().models().equals(scene.geometry().models()) || !old.geometry().boxes().equals(scene.geometry().boxes()));
        boolean actors = !old.actors().bytes().equals(scene.actors().bytes());
        boolean lights = !old.lights().bytes().equals(scene.lights().bytes());
        boolean spatial = spatialChange(old, scene, geometry, actors);
        // 阴影体覆盖完整发光面。仅颜色、强度或扩散角改变时，复用几何分桶。
        boolean trace = geometry || spatial || (lights && movedLights(old.lights(), scene.lights()));
        return new SceneDelta(geometry, actors, lights, trace, false, false, spatial);
    }

    private static boolean movedLights(LightData old, LightData now) {
        if (old.pointEnd() != now.pointEnd() || old.areas() != now.areas()) return true;
        for (int i = 0; i < now.pointEnd() + now.areas(); ++i) {
            int base = HEADER + i * LIGHT;
            // 前三个 float 为位置，面光另比较边长和旋转四元数。
            if (old.bytes().getLong(base) != now.bytes().getLong(base) ||
                    old.bytes().getInt(base + 8) != now.bytes().getInt(base + 8)) return true;
            if (i >= now.pointEnd() && (old.bytes().getInt(base + 12) != now.bytes().getInt(base + 12) ||
                    old.bytes().getLong(base + 32) != now.bytes().getLong(base + 32) ||
                    old.bytes().getLong(base + 40) != now.bytes().getLong(base + 40))) return true;
        }
        return false;
    }

    private boolean spatialChange(PackedScene submitted, PackedScene scene, boolean geometry, boolean actors) {
        if (geometry) {
            var before = submitted.geometry();
            var after = scene.geometry();
            if (before.boxCount() != after.boxCount() || before.modelCount() != after.modelCount()) return true;
            for (int i = HEADER; i < after.models().limit(); i += MODEL) {
                if (before.models().getLong(i) != after.models().getLong(i)) return true;
            }
            for (int i = 0; i < after.boxes().limit(); i += BOX) {
                for (int j = 0; j < 80; j += 8) {
                    if (before.boxes().getLong(i + j) != after.boxes().getLong(i + j)) return true;
                }
            }
        }
        if (!actors) return false;
        var old = submitted.actors().bytes();
        var now = scene.actors().bytes();
        if (old.remaining() != now.remaining()) return true;
        // 跳过 Actor 颜色和材质覆盖，比较矩阵、模型号和世界实例起点
        for (int i = HEADER; i < now.limit(); i += ACTOR) {
            if (old.getLong(i + 96) != now.getLong(i + 96)) return true;
            for (int j = 0; j < 64; j += 8) if (old.getLong(i + j) != now.getLong(i + j)) return true;
        }
        return false;
    }

    private ResourceNeeds requirements(PackedScene scene, Extent extent) {
        int w = extent.width(), h = extent.height();
        checkSize(w, h);
        var options = config.options();
        var sizes = new SceneSizes(scene.geometry().modelCount(), scene.geometry().boxCount(), scene.actors().count(),
                scene.lights().bytes().getInt(0), scene.actors().instances());
        int shadows = sizes.actors > 65535 ? 0 : Math.min(TraceLayout.SHADOW_LIGHTS, sizes.lights);
        long tiles = options.trace() && !config.rayQuery() ? (long) Math.ceilDiv(w, 8) * Math.ceilDiv(h, 8) : 0;
        var previous = active == null || reservedSubmissions >= SHADOW_RESERVE_SUBMISSIONS ? null : active.trace.layout;
        return new ResourceNeeds(sizes, TraceLayout.fit(shadows, tiles, previous));
    }

    private void checkSize(int w, int h) {
        if (w < 1 || h < 1 || w > config.limits().image2D() || h > config.limits().image2D()) {
            throw new IllegalArgumentException("图像尺寸超出限制 " + w + "×" + h);
        }
    }

    private Buffer buffer(Buffer old, long bytes, int usage) {
        if ((usage & VK_BUFFER_USAGE_STORAGE_BUFFER_BIT) != 0 && bytes > config.limits().storageBytes()) {
            throw new IllegalArgumentException("SSBO 超出设备限制 " + bytes);
        }
        if (old != null && old.desc.bytes() >= bytes) return old;
        if (old != null) replaced.add(old);
        var result = memory.allocate(new BufferDesc(bytes, usage));
        created.add(result);
        return result;
    }

    private ImageView image(ImageView old, ImageDesc desc) {
        if (old != null && old.image().desc.equals(desc)) return old;
        checkSize(desc.width(), desc.height());
        if (desc.type() == VK_IMAGE_TYPE_3D && Math.max(desc.width(), Math.max(desc.height(), desc.depth())) > config.limits().image3D()) {
            throw new IllegalArgumentException("体纹理尺寸超出设备限制 " + desc);
        }
        if (old != null) replaced.add(old.image());
        var result = memory.allocate(desc);
        created.add(result);
        return memory.view(result);
    }

    private ImageView color(ImageView old, int format, int width, int height, int usage) {
        return image(old, ImageDesc.color(format, width, height, usage));
    }

    private SceneBuffers ensureScene(SceneSizes sizes) {
        var old = active == null ? null : active.buffers;
        var previous = old == null ? null : old.world;
        long count = sizes.instances;
        long keys = count < 512 ? 0 : 2 * count;
        var world = new WorldGeometry(buffer(previous == null ? null : previous.instances, 32 + Math.max(1,count) * 32, SSBO),
                buffer(previous == null ? null : previous.inverses, Math.max(1, sizes.boxes + (long) sizes.actors) * 64L, SSBO),
                config.rayQuery() ? null : buffer(previous == null ? null : previous.nodes, 16 + Math.max(1, 2 * count - 1) * 48, SSBO),
                config.rayQuery() ? null : buffer(previous == null ? null : previous.workspace, keys * 8 + 32 * (1 + count / 8 + count / 128), SSBO));
        boolean radiosity = config.options().radiosity();
        long cells = (long) RADIOSITY_SIZE * RADIOSITY_SIZE * RADIOSITY_SIZE;
        return new SceneBuffers(buffer(old == null ? null : old.camera, 224,
                VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT),
                buffer(old == null ? null : old.models, 16 + 32L * Math.max(1, sizes.models), SSBO),
                buffer(old == null ? null : old.boxes, Math.max(1, sizes.boxes) * 192L, SSBO),
                buffer(old == null ? null : old.actors, 16 + 112L * Math.max(1, sizes.actors), SSBO),
                buffer(old == null ? null : old.lights, 16 + 64L * Math.max(1, sizes.lights), SSBO), world,
                radiosity ? buffer(old == null ? null : old.patches, 384L * Math.max(1, sizes.models), SSBO) : null,
                radiosity ? buffer(old == null ? null : old.cells, (cells * 54 + cells / 64 * 24) * 4, SSBO) : null);
    }

    private TraceStorage ensureTrace(TraceLayout layout) {
        var old = active == null ? null : active.trace.buffer;
        return new TraceStorage(buffer(old, layout.requiredBytes(), SSBO | VK_BUFFER_USAGE_INDIRECT_BUFFER_BIT), layout);
    }

    private ScreenImages ensureScreen(Extent extent) {
        var old = active == null ? null : active.screen;
        if (old != null && old.extent.equals(extent)) return old;
        int w = extent.width(), h = extent.height();
        var options = config.options();
        var formats = config.formats();
        var g = old == null ? null : old.geometry;
        var f = formats.geometry();
        var geometry = new GBuffer(
                color(g == null ? null : g.albedo, f.get(0), w, h, COLOR),
                color(g == null ? null : g.normal, f.get(1), w, h, COLOR),
                color(g == null ? null : g.depth, f.get(2), w, h, COLOR),
                color(g == null ? null : g.geometric, f.get(3), w, h, COLOR),
                options.dtaa() ? color(g == null ? null : g.faceEdges, f.get(4), w, h, COLOR) : null,
                image(g == null ? null : g.tests, new ImageDesc(formats.depthStencil(), w, h, 1, 1, 1,
                        VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT,
                        VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT)));
        float stride = (float) Math.min(2.0 * Integer.highestOneBit(Math.max(w, h)), 1.0 / options.reflectionScale());
        int rw = Math.max(1, (int) Math.ceil(w / (double) stride)), rh = Math.max(1, (int) Math.ceil(h / (double) stride));
        boolean filterReflection = options.trace() && options.smaa();
        return new ScreenImages(extent, stride, geometry,
                color(old == null ? null : old.primary, formats.hdr(), w, h, STORAGE),
                options.trace() ? color(old == null ? null : old.reflection, formats.hdr(), rw, rh, STORAGE) : null,
                options.dtaa() && options.trace() ? color(old == null ? null : old.reflectionFace,
                        stride == 1f ? VK_FORMAT_R32_UINT : VK_FORMAT_R32G32_UINT, rw, rh, STORAGE) : null,
                options.smaa() ? smaa(old == null ? null : old.mainAA, w, h) : null,
                filterReflection ? smaa(old == null ? null : old.reflectionAA, rw, rh) : null,
                filterReflection ? color(old == null ? null : old.filteredReflection, formats.hdr(), rw, rh, STORAGE) : null,
                options.smaa() ? color(old == null ? null : old.composed, formats.output(), w, h, COLOR) : null);
    }

    private SmaaImages smaa(SmaaImages old, int w, int h) {
        return new SmaaImages(color(old == null ? null : old.edges, VK_FORMAT_R8G8_UNORM, w, h, STORAGE),
                color(old == null ? null : old.weights, config.formats().output(), w, h, COLOR));
    }

    private ImageView volume(ImageView old, int w, int h, int depth) {
        return image(old, new ImageDesc(config.formats().hdr(), w, h, depth, 1, 1, VK_IMAGE_VIEW_TYPE_3D,
                VK_IMAGE_ASPECT_COLOR_BIT, STORAGE | (depth == 1 ? VK_IMAGE_USAGE_TRANSFER_DST_BIT : 0)));
    }

    private LightingImages ensureLighting(PackedScene scene) {
        var old = active == null ? null : active.lighting;
        int size = config.options().radiosity() ? RADIOSITY_SIZE : 1;
        var irradiance = old == null ? volume(null, size, size, size == 1 ? 1 : size * 6) : old.irradiance;
        var options = config.options().fog();
        var extent = scene.extent();
        boolean enabled = scene.fog().enabled();
        int w = enabled ? extent.width() : 1, h = enabled ? extent.height() : 1;
        int spacing = Math.max(options.sampleSpacing(), Math.ceilDiv(Math.max(w, h), options.maxLongEdge()));
        var samples = color(old == null ? null : old.fogSamples, config.formats().hdr(),
                Math.ceilDiv(w, spacing), Math.ceilDiv(h, spacing), STORAGE);
        var fog = color(old == null ? null : old.fog, config.formats().hdr(), w, h, STORAGE);
        return new LightingImages(irradiance, samples, fog);
    }

    private Sampler sampler(int filter, int mip) {
        var result = memory.sampler(new SamplerDesc(filter, mip, VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE));
        created.add(result);
        return result;
    }

    private ImageView atlas(int format, int width, int height, int levels) {
        return image(null, new ImageDesc(format, width, height, 1, 1, levels, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, TABLE));
    }

    private Tables ensureTables(PackedScene scene) {
        var old = active == null ? null : active.tables;
        boolean ltc = scene.lights().areas() != 0;
        if (old != null && (!ltc || old.matrix != null)) return old;
        var options = config.options();
        var atlas = scene.assets().atlas();
        int w = atlas.base().albedo().getWidth(), h = atlas.base().albedo().getHeight(), n = atlas.levels().size();
        int rgba = VK_FORMAT_R8G8B8A8_UNORM;
        return new Tables(old == null ? atlas(VK_FORMAT_R8G8B8A8_SRGB, w, h, n) : old.albedo,
                old == null ? atlas(rgba, w, h, n) : old.normal,
                old == null ? atlas(rgba, w, h, n) : old.pbr,
                ltc ? color(null, config.formats().hdr(), 64, 64, TABLE) : null,
                ltc ? color(null, config.formats().hdr(), 64, 64, TABLE) : null,
                old != null ? old.smaaArea : options.smaa() ? color(null, VK_FORMAT_R8G8_UNORM, 160, 560, TABLE) : null,
                old != null ? old.smaaSearch : options.smaa() ? color(null, VK_FORMAT_R8_UNORM, 64, 16, TABLE) : null,
                old != null ? old.nearest : sampler(VK_FILTER_NEAREST, VK_SAMPLER_MIPMAP_MODE_NEAREST),
                old != null ? old.linear : sampler(VK_FILTER_LINEAR, VK_SAMPLER_MIPMAP_MODE_LINEAR),
                old != null ? old.atlas : sampler(VK_FILTER_NEAREST, VK_SAMPLER_MIPMAP_MODE_LINEAR));
    }

    public void commit(PreparedFrame frame) {
        if (frame != pending) throw new IllegalArgumentException("提交对象不匹配");
        references.addAll(created);
        for (var resource : replaced) {
            references.remove(resource);
            memory.retire(resource);
        }
        created.clear();
        replaced.clear();
        reservedSubmissions = frame.trace.layout.hasReserve() ? reservedSubmissions + 1 : 0;
        active = frame;
        pending = null;
    }

    public void discard(PreparedFrame frame) {
        if (frame != pending) throw new IllegalArgumentException("取消对象不匹配");
        cancelAllocations();
    }

    private void cancelAllocations() {
        created.forEach(memory::retire);
        created.clear();
        replaced.clear();
        pending = null;
    }

    @Override
    public void close() {
        cancelAllocations();
        references.forEach(memory::retire);
        references.clear();
        active = null;
    }
}
