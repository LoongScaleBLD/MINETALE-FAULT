package cn.jehorstudio.minetale.kernel.engine.render.vk;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.spvc.SpvcReflectedResource;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.lwjgl.util.shaderc.Shaderc.*;
import static org.lwjgl.util.spvc.Spv.*;
import static org.lwjgl.util.spvc.Spvc.*;

/** 构建期编译 DT 的全部有效变体 */
public final class ShaderBuild {
    private static final Pattern INCLUDE = Pattern.compile("(?m)^\\s*#include\\s+\"([^\"]+)\"[^\\n]*");
    private final long compiler = shaderc_compiler_initialize();


    private record ShaderSource(String name, String text, int kind) {}
    private record VariantKey(String macros) {
        boolean fogWithoutTraversal() {
            return switch (macros) {
                case "SINGLE_LIGHT", "TWO_LIGHTS", "TWO_LIGHTS SPARSE", "CLASSIFY" -> true;
                default -> false;
            };
        }

        String suffix() {
            return macros.isBlank() ? "" : "+" + String.join("+", macros.split(" "));
        }
    }
    private record ShaderArtifact(String key, ByteBuffer bytes) {}
    private record ShaderLayout(String stage, int push, List<String> bindings) {
        String manifest() {
            return (stage + " " + push + " " + String.join(" ", bindings)).stripTrailing();
        }
    }

    public static void main(String[] args) throws Exception {
        var build = new ShaderBuild();
        try {
            build.run(Path.of(args[0]), Path.of(args[1]));
        } finally {
            shaderc_compiler_release(build.compiler);
        }
    }

    private void run(Path root, Path dest) throws IOException {
        var index = dest.resolve("manifest.txt");
        var previous = new HashSet<Path>();
        if (Files.isRegularFile(index)) {
            for (String line : Files.readAllLines(index)) previous.add(dest.resolve(line.split(" ", 2)[0] + ".spv"));
        }
        var manifest = new ArrayList<String>();
        try (var paths = Files.walk(root.resolve("render"))) {
            for (Path path : paths.filter(p -> p.toString().matches(".*\\.(comp|vert|frag)")).sorted().toList()) {
                var name = root.resolve("render").relativize(path).toString().replace('\\', '/');
                var source = new ShaderSource(name, expand(path), name.endsWith(".comp") ? shaderc_compute_shader :
                        name.endsWith(".frag") ? shaderc_fragment_shader : shaderc_vertex_shader);
                var modes = new ArrayList<>(variants(name));
                if (source.text.contains("GL_EXT_ray_query")) {
                    for (var mode : List.copyOf(modes)) {
                        // 雾分类与有保证的区间积分只访问投影表。粗着色直接入队，只有带面光的补算变体查询几何。
                        if (!mode.fogWithoutTraversal() && !mode.macros.endsWith(" COARSE") &&
                                (!mode.macros.endsWith(" QUEUED") || mode.macros.contains("AREA_LIGHTING")))
                            modes.add(new VariantKey((mode.macros + " RAY_QUERY").trim()));
                    }
                }
                for (var variant : modes) {
                    var shader = compile(source, variant);
                    var layout = reflect(shader);
                    // 雾分类和纯区间内核没有光追变体。若又引入遍历，硬件路径会读取未构建的软件 BVH
                    if (variant.fogWithoutTraversal() && layout.bindings.stream().anyMatch(
                            b -> b.startsWith("0.17.") || b.startsWith("0.18."))) {
                        throw new IllegalStateException(shader.key + " 不应引用射线加速结构");
                    }
                    var output = dest.resolve(shader.key + ".spv");
                    previous.remove(output);
                    Files.createDirectories(output.getParent());
                    try (var out = Files.newByteChannel(output, java.nio.file.StandardOpenOption.CREATE,
                            java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.WRITE)) {
                        while (shader.bytes.hasRemaining()) out.write(shader.bytes);
                    }
                    manifest.add(shader.key + " " + layout.manifest());
                }
            }
        }
        if (!previous.isEmpty()) {
            try (var files = Files.walk(dest)) {
                for (var file : files.filter(previous::contains).filter(Files::isRegularFile).toList()) Files.delete(file);
            }
        }
        Files.write(index, manifest);
        System.out.println("Vulkan 着色器变体 " + manifest.size());
    }

    private static List<VariantKey> variants(String name) {
        List<String> modes = List.of("");
        if (name.startsWith("geometry/scene.")) {
            modes = List.of("", "OPAQUE", "DEPTH_ONLY", "DEPTH_ONLY OPAQUE", "DTAA", "OPAQUE DTAA");
        } else if (name.equals("surface_shading/shade.comp")) {
            var list = new ArrayList<String>();
            for (String prefix : List.of("", "PRIMARY", "PRIMARY REFLECTION", "PRIMARY REFLECTION FILTERED_REFLECTION")) {
                for (String option : List.of("", "VOLUMES_ONLY", "AREA_LIGHTING", "AREA_LIGHTING VOLUMES_ONLY")) {
                    String mode = (prefix + " " + option).trim();
                    list.add(mode);
                    if (prefix.equals("PRIMARY")) list.add(mode + " DTAA");
                    if (prefix.equals("PRIMARY REFLECTION")) {
                        list.add(mode + " DTAA MIRROR");
                        list.add(mode + " DTAA MIRROR NATIVE");
                    }
                }
                if (!prefix.contains("PRIMARY")) list.add((prefix + " VOLUMES_ONLY OPAQUE_REFLECTION").trim());
            }
            for (String mode : List.copyOf(list)) {
                // 灯表仅用于超出阴影缓存的主画面，反射命中点可能位于屏幕外
                if (mode.startsWith("PRIMARY") && !mode.contains("VOLUMES_ONLY")) {
                    list.add(mode + " LIGHT_TILES");
                }
                if (!mode.startsWith("PRIMARY")) {
                    list.add((mode + " MIRROR").trim());
                    list.add((mode + " MIRROR NATIVE").trim());
                }
            }
            list.add("PRIMARY REFLECTION VOLUMES_ONLY DTAA MIRROR COARSE");
            list.add("PRIMARY REFLECTION VOLUMES_ONLY DTAA MIRROR QUEUED");
            list.add("PRIMARY REFLECTION AREA_LIGHTING VOLUMES_ONLY DTAA MIRROR COARSE");
            list.add("PRIMARY REFLECTION AREA_LIGHTING VOLUMES_ONLY DTAA MIRROR QUEUED");
            modes = list;
        } else if (name.equals("fog/resolve.comp")) {
            modes = List.of("", "SINGLE_LIGHT", "TWO_LIGHTS", "CLASSIFY", "SPARSE", "TWO_LIGHTS SPARSE");
        } else if (name.equals("fog/scatter.comp")) {
            modes = List.of("", "SINGLE_LIGHT", "TWO_LIGHTS");
        } else if (name.equals("smaa/edges.comp")) modes = List.of("", "DISPLAY");
        else if (name.equals("smaa/blend.comp")) modes = List.of("DEPTH_IN_ALPHA");
        return modes.stream().map(VariantKey::new).toList();
    }

    private static String expand(Path path) throws IOException {
        var matcher = INCLUDE.matcher(Files.readString(path));
        var text = new StringBuilder();
        while (matcher.find()) {
            var nested = path.resolveSibling(matcher.group(1)).normalize();
            matcher.appendReplacement(text, Matcher.quoteReplacement("\n" + expand(nested) + "\n"));
        }
        return matcher.appendTail(text).toString();
    }

    private ShaderArtifact compile(ShaderSource source, VariantKey variants) {
        String key = source.name + variants.suffix();
        long options = shaderc_compile_options_initialize();
        try {
            shaderc_compile_options_set_target_env(options, shaderc_target_env_vulkan, shaderc_env_version_vulkan_1_3);
            shaderc_compile_options_set_target_spirv(options, shaderc_spirv_version_1_5);
            shaderc_compile_options_set_optimization_level(options, shaderc_optimization_level_performance);
            if (!variants.macros.isEmpty()) {
                for (var macro : variants.macros.split(" ")) shaderc_compile_options_add_macro_definition(options, "DT_" + macro, "1");
            }
            var sourceText = org.lwjgl.system.MemoryUtil.memUTF8(variants.macros.contains("RAY_QUERY")
                    ? source.text.replace("#version 450", "#version 460") : source.text, false);
            long result;
            try (var stack = MemoryStack.stackPush()) {
                result = shaderc_compile_into_spv(compiler, sourceText, source.kind, stack.UTF8(key), stack.UTF8("main"), options);
            } finally {
                org.lwjgl.system.MemoryUtil.memFree(sourceText);
            }
            try {
                if (shaderc_result_get_compilation_status(result) != shaderc_compilation_status_success) {
                    throw new IllegalStateException(key + "\n" + shaderc_result_get_error_message(result));
                }
                var data = Objects.requireNonNull(shaderc_result_get_bytes(result));
                return new ShaderArtifact(key, ByteBuffer.allocateDirect(data.remaining()).order(data.order()).put(data).flip());
            } finally {
                shaderc_result_release(result);
            }
        } finally {
            shaderc_compile_options_release(options);
        }
    }

    private static void check(int result) {
        if (result != SPVC_SUCCESS) throw new IllegalStateException("SPIRV-Cross 返回 " + result);
    }

    private ShaderLayout reflect(ShaderArtifact shader) {
        try (var stack = MemoryStack.stackPush()) {
            var pointer = stack.mallocPointer(1);
            check(spvc_context_create(pointer));
            long context = pointer.get(0);
            try {
                check(spvc_context_parse_spirv(context, shader.bytes.asIntBuffer(), shader.bytes.remaining() / 4, pointer));
                check(spvc_context_create_compiler(context, SPVC_BACKEND_NONE, pointer.get(0), SPVC_CAPTURE_MODE_TAKE_OWNERSHIP, pointer));
                long c = pointer.get(0);
                String stage = switch (spvc_compiler_get_execution_model(c)) {
                    case SpvExecutionModelVertex -> "vert";
                    case SpvExecutionModelFragment -> "frag";
                    case SpvExecutionModelGLCompute -> "comp";
                    default -> throw new IllegalStateException(shader.key);
                };
                check(spvc_compiler_create_shader_resources(c, pointer));
                long resources = pointer.get(0);
                var count = stack.mallocPointer(1);
                int push = 0;
                List<String> bindings = new ArrayList<>();
                for (int kind : new int[]{SPVC_RESOURCE_TYPE_UNIFORM_BUFFER, SPVC_RESOURCE_TYPE_STORAGE_BUFFER,
                        SPVC_RESOURCE_TYPE_SAMPLED_IMAGE, SPVC_RESOURCE_TYPE_STORAGE_IMAGE, SPVC_RESOURCE_TYPE_ACCELERATION_STRUCTURE, SPVC_RESOURCE_TYPE_PUSH_CONSTANT}) {
                    check(spvc_resources_get_resource_list_for_type(resources, kind, pointer, count));
                    if (count.get(0) == 0) continue;
                    var items = SpvcReflectedResource.create(pointer.get(0), (int) count.get(0));
                    for (var item : items) {
                        long type = spvc_compiler_get_type_handle(c, item.type_id());
                        if (spvc_type_get_num_array_dimensions(type) != 0) throw new IllegalArgumentException("描述符数量须为 1");
                        if (kind == SPVC_RESOURCE_TYPE_PUSH_CONSTANT) {
                            long block = spvc_compiler_get_type_handle(c, item.base_type_id());
                            check(spvc_compiler_get_declared_struct_size(c, block, pointer));
                            push = Math.toIntExact(pointer.get(0));
                            continue;
                        }
                        int set = spvc_compiler_get_decoration(c, item.id(), SpvDecorationDescriptorSet);
                        int slot = spvc_compiler_get_decoration(c, item.id(), SpvDecorationBinding);
                        String key = set + "." + slot;
                        String binding = switch (kind) {
                            case SPVC_RESOURCE_TYPE_ACCELERATION_STRUCTURE -> "a";
                            case SPVC_RESOURCE_TYPE_UNIFORM_BUFFER -> "u";
                            case SPVC_RESOURCE_TYPE_STORAGE_BUFFER -> "b";
                            case SPVC_RESOURCE_TYPE_SAMPLED_IMAGE -> "s";
                            case SPVC_RESOURCE_TYPE_STORAGE_IMAGE -> "i" + spvc_type_get_image_storage_format(type);
                            default -> throw new IllegalStateException(shader.key);
                        };
                        bindings.add(key + "." + binding);
                    }
                }
                Collections.sort(bindings);
                return new ShaderLayout(stage, push, bindings);
            } finally {
                spvc_context_destroy(context);
            }
        }
    }
}
