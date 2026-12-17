package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.VK13.*;

/** 管线由 SPIR-V 变体、附件格式和固定状态决定，视口、裁剪及附件视图在录制时指定 */
public final class PipelineLibrary implements AutoCloseable {
    public record ShaderKey(String root, String name) {}
    public record BindingKey(int set, int binding) {}
    public record Binding(BindingKey key, int type, int stages, int imageFormat) {}
    public record AttachmentFormats(List<Integer> colors, int depthStencil) {
        public AttachmentFormats { colors = List.copyOf(colors); }
    }
    public record RasterState(int cull, int frontFace, float depthBias, float slopeBias) {}
    public record DepthStencilState(boolean depthTest, boolean depthWrite, int compare, boolean stencil,
                                    int stencilCompare, int passOp, int reference) {}
    public record ColorState(int writeMask) {}
    public record GraphicsKey(ShaderKey vertex, ShaderKey fragment, AttachmentFormats formats, int topology,
                              RasterState raster, DepthStencilState tests, ColorState colors, int samples) {}
    public record ComputePipeline(long handle, PipelineLayout layout) {}
    public record GraphicsPipeline(long handle, PipelineLayout layout) {}
    public record VariantSet(List<ShaderKey> compute, List<GraphicsKey> graphics) {}
    private record ShaderLayout(int stage, int pushBytes, List<Binding> bindings) {}

    public static final class PipelineLayout {
        final long handle;
        final long[] sets;
        final int pushBytes, pushStages;
        final List<Binding> bindings;

        private PipelineLayout(long handle, long[] sets, int pushBytes, int pushStages, List<Binding> bindings) {
            this.handle = handle;
            this.sets = sets;
            this.pushBytes = pushBytes;
            this.pushStages = pushStages;
            this.bindings = bindings;
        }
        public List<Binding> bindings() { return bindings; }
        public int pushBytes() { return pushBytes; }
    }

    private final VkDevice device;
    private final Map<ShaderKey, ComputePipeline> computes = new HashMap<>();
    private final Map<GraphicsKey, GraphicsPipeline> graphics = new HashMap<>();
    private final Map<String, Map<String, ShaderLayout>> manifests = new HashMap<>();
    private final Map<List<ShaderKey>, PipelineLayout> layouts = new HashMap<>();

    PipelineLibrary(VkDevice device) { this.device = device; }

    public boolean contains(ShaderKey shader) {
        return manifests.computeIfAbsent(shader.root, this::readManifest).containsKey(shader.name);
    }

    public ComputePipeline compute(ShaderKey shader) {
        return computes.computeIfAbsent(shader, this::createCompute);
    }

    public GraphicsPipeline graphics(GraphicsKey key) {
        return graphics.computeIfAbsent(key, this::createGraphics);
    }

    public void warmup(VariantSet variants) {
        variants.compute.forEach(this::compute);
        variants.graphics.forEach(this::graphics);
    }

    private static InputStream open(String name) {
        var stream = PipelineLibrary.class.getResourceAsStream(name);
        if (stream == null) throw new IllegalStateException("找不到着色器资源 " + name);
        return stream;
    }

    private Map<String, ShaderLayout> readManifest(String root) {
        var result = new HashMap<String, ShaderLayout>();
        try (var reader = new BufferedReader(new InputStreamReader(open(root + "manifest.txt"), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                String[] fields = line.split(" ");
                int stage = switch (fields[1]) {
                    case "vert" -> VK_SHADER_STAGE_VERTEX_BIT;
                    case "frag" -> VK_SHADER_STAGE_FRAGMENT_BIT;
                    case "comp" -> VK_SHADER_STAGE_COMPUTE_BIT;
                    default -> throw new IllegalArgumentException(line);
                };
                var bindings = new ArrayList<Binding>();
                for (int i = 3; i < fields.length; i++) {
                    var values = fields[i].split("\\.");
                    var key = new BindingKey(Integer.parseInt(values[0]), Integer.parseInt(values[1]));
                    int type = switch (values[2].charAt(0)) {
                        case 'a' -> KHRAccelerationStructure.VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR;
                        case 'u' -> VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
                        case 'b' -> VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
                        case 's' -> VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
                        case 'i' -> VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
                        default -> throw new IllegalArgumentException(line);
                    };
                    int format = type == VK_DESCRIPTOR_TYPE_STORAGE_IMAGE ? imageFormat(Integer.parseInt(values[2].substring(1))) : 0;
                    bindings.add(new Binding(key, type, stage, format));
                }
                result.put(fields[0], new ShaderLayout(stage, Integer.parseInt(fields[2]), bindings));
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        return result;
    }

    // SPIR-V Image Format 枚举与 VkFormat 的数值不同。
    private static int imageFormat(int format) {
        return switch (format) {
            case 1 -> VK_FORMAT_R32G32B32A32_SFLOAT;
            case 2 -> VK_FORMAT_R16G16B16A16_SFLOAT;
            case 3 -> VK_FORMAT_R32_SFLOAT;
            case 6 -> VK_FORMAT_R32G32_SFLOAT;
            case 13 -> VK_FORMAT_R8G8_UNORM;
            case 30 -> VK_FORMAT_R32G32B32A32_UINT;
            case 33 -> VK_FORMAT_R32_UINT;
            case 35 -> VK_FORMAT_R32G32_UINT;
            default -> throw new IllegalArgumentException("SPIR-V 图像格式 " + format);
        };
    }

    private PipelineLayout createLayout(List<ShaderKey> keys) {
        int pushBytes = 0, pushStages = 0, setCount = 0;
        var bindings = new LinkedHashMap<BindingKey, Binding>();
        for (ShaderKey key : keys) {
            var metadata = manifests.computeIfAbsent(key.root, this::readManifest).get(key.name);
            if (metadata == null) throw new IllegalArgumentException("缺少变体 " + key.name);
            if (metadata.pushBytes > 0) {
                pushBytes = Math.max(pushBytes, metadata.pushBytes);
                pushStages |= metadata.stage;
            }
            for (var item : metadata.bindings) {
                setCount = Math.max(setCount, item.key.set + 1);
                bindings.merge(item.key, item, (a, b) -> {
                    if (a.type != b.type || a.imageFormat != b.imageFormat) throw new IllegalStateException("描述符布局冲突 " + a.key);
                    return new Binding(a.key, a.type, a.stages | b.stages, a.imageFormat);
                });
            }
        }

        long[] sets = new long[setCount];
        try (var stack = MemoryStack.stackPush()) {
            var out = stack.mallocLong(1);
            for (int set = 0; set < setCount; ++set) {
                var list = VkDescriptorSetLayoutBinding.calloc(bindings.size(), stack);
                int count = 0;
                for (var item : bindings.values()) {
                    if (item.key.set != set) continue;
                    list.get(count++).binding(item.key.binding).descriptorCount(1).descriptorType(item.type).stageFlags(item.stages);
                }
                var info = VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default();
                if (count > 0) info.pBindings(list.limit(count));
                check(vkCreateDescriptorSetLayout(device, info, null, out), "vkCreateDescriptorSetLayout");
                sets[set] = out.get(0);
            }
            var info = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default();
            if (sets.length > 0) info.pSetLayouts(stack.longs(sets));
            if (pushBytes > 0) info.pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(pushStages).size(pushBytes));
            check(vkCreatePipelineLayout(device, info, null, out), "vkCreatePipelineLayout");
            return new PipelineLayout(out.get(0), sets, pushBytes, pushStages, List.copyOf(bindings.values()));
        } catch (Throwable error) {
            for (long set : sets) if (set != 0) vkDestroyDescriptorSetLayout(device, set, null);
            throw error;
        }
    }

    private long module(ShaderKey shader) {
        try (var stream = open(shader.root + shader.name + ".spv"); var stack = MemoryStack.stackPush()) {
            byte[] bytes = stream.readAllBytes();
            var data = MemoryUtil.memAlloc(bytes.length);
            try {
                var info = VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(data.put(bytes).flip());
                var out = stack.mallocLong(1);
                check(vkCreateShaderModule(device, info, null, out), "vkCreateShaderModule " + shader.name);
                return out.get(0);
            } finally {
                MemoryUtil.memFree(data);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private ComputePipeline createCompute(ShaderKey key) {
        var layout = layouts.computeIfAbsent(List.of(key), this::createLayout);
        long shader = module(key);
        try (var stack = MemoryStack.stackPush()) {
            var info = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(layout.handle);
            info.stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(shader).pName(stack.UTF8("main"));
            var out = stack.mallocLong(1);
            check(vkCreateComputePipelines(device, 0, info, null, out), "vkCreateComputePipelines " + key.name);
            return new ComputePipeline(out.get(0), layout);
        } finally {
            vkDestroyShaderModule(device, shader, null);
        }
    }

    private GraphicsPipeline createGraphics(GraphicsKey key) {
        var layout = layouts.computeIfAbsent(List.of(key.vertex, key.fragment), this::createLayout);
        long vert = module(key.vertex);
        long frag = 0;
        try (var stack = MemoryStack.stackPush()) {
            frag = module(key.fragment);
            var stages = VkPipelineShaderStageCreateInfo.calloc(2, stack);
            stages.get(0).sType$Default().stage(VK_SHADER_STAGE_VERTEX_BIT).module(vert).pName(stack.UTF8("main"));
            stages.get(1).sType$Default().stage(VK_SHADER_STAGE_FRAGMENT_BIT).module(frag).pName(stack.UTF8("main"));
            var formats = stack.mallocInt(key.formats.colors.size());
            for (int format : key.formats.colors) formats.put(format);
            var rendering = VkPipelineRenderingCreateInfo.calloc(stack).sType$Default().pColorAttachmentFormats(formats.flip())
                    .depthAttachmentFormat(key.formats.depthStencil).stencilAttachmentFormat(key.formats.depthStencil);
            var viewport = VkPipelineViewportStateCreateInfo.calloc(stack).sType$Default().viewportCount(1).scissorCount(1);
            var raster = VkPipelineRasterizationStateCreateInfo.calloc(stack).sType$Default().lineWidth(1f)
                    .polygonMode(VK_POLYGON_MODE_FILL).frontFace(key.raster.frontFace).cullMode(key.raster.cull)
                    .depthBiasEnable(key.raster.depthBias != 0 || key.raster.slopeBias != 0)
                    .depthBiasConstantFactor(key.raster.depthBias).depthBiasSlopeFactor(key.raster.slopeBias);
            var tests = VkPipelineDepthStencilStateCreateInfo.calloc(stack).sType$Default()
                    .depthTestEnable(key.tests.depthTest).depthWriteEnable(key.tests.depthWrite)
                    .depthCompareOp(key.tests.compare).stencilTestEnable(key.tests.stencil);
            tests.front().set(VK_STENCIL_OP_KEEP, key.tests.passOp, VK_STENCIL_OP_KEEP, key.tests.stencilCompare,
                    255, 255, key.tests.reference);
            tests.back().set(tests.front());
            var colors = VkPipelineColorBlendAttachmentState.calloc(key.formats.colors.size(), stack);
            for (var color : colors) color.colorWriteMask(key.colors.writeMask);
            var dynamic = VkPipelineDynamicStateCreateInfo.calloc(stack).sType$Default()
                    .pDynamicStates(stack.ints(VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR));
            var info = VkGraphicsPipelineCreateInfo.calloc(1, stack).sType$Default().pNext(rendering).pStages(stages)
                    .pVertexInputState(VkPipelineVertexInputStateCreateInfo.calloc(stack).sType$Default())
                    .pInputAssemblyState(VkPipelineInputAssemblyStateCreateInfo.calloc(stack).sType$Default().topology(key.topology))
                    .pRasterizationState(raster).pViewportState(viewport).pDepthStencilState(tests).pDynamicState(dynamic)
                    .pMultisampleState(VkPipelineMultisampleStateCreateInfo.calloc(stack).sType$Default().rasterizationSamples(key.samples))
                    .pColorBlendState(VkPipelineColorBlendStateCreateInfo.calloc(stack).sType$Default().pAttachments(colors))
                    .layout(layout.handle);
            var out = stack.mallocLong(1);
            check(vkCreateGraphicsPipelines(device, 0, info, null, out), "vkCreateGraphicsPipelines " + key.fragment.name);
            return new GraphicsPipeline(out.get(0), layout);
        } finally {
            if (frag != 0) vkDestroyShaderModule(device, frag, null);
            vkDestroyShaderModule(device, vert, null);
        }
    }

    @Override
    public void close() {
        for (var pipe : computes.values()) vkDestroyPipeline(device, pipe.handle, null);
        for (var pipe : graphics.values()) vkDestroyPipeline(device, pipe.handle, null);
        for (var layout : layouts.values()) {
            vkDestroyPipelineLayout(device, layout.handle, null);
            for (var set : layout.sets) vkDestroyDescriptorSetLayout(device, set, null);
        }
    }
}
