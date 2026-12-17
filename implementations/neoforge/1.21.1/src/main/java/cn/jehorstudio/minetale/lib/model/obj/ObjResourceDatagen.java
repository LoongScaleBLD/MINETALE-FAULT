package cn.jehorstudio.minetale.lib.model.obj;

import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.loaders.ObjModelBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** 生成 OBJ、材质、贴图、图集来源和 NeoForge 模型 JSON，模型 ID 与 Kernel 一致。 */
public class ObjResourceDatagen implements DataProvider {
    private final PackOutput output;
    private final ExistingFileHelper existingFiles;

    public ObjResourceDatagen(PackOutput output, ExistingFileHelper existingFiles){
        this.output=output;
        this.existingFiles=existingFiles;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache){
        Path root = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK);
        List<Exception> failures = new ArrayList<>();
        List<CompletableFuture<?>> tasks = new ArrayList<>();
        JsonArray sprites = new JsonArray();

        for (Model.ObjModel model : Model.ObjModel.values()){
            ResourceLocation id = ResourceLocation.parse(model.getModelID());
            String name = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
            String source = "assets/model/obj/" + id.getPath() + "/" + name;
            ResourceLocation obj = id.withPath(path -> "models/obj/" + path + ".obj");
            ResourceLocation mtl = id.withPath(path -> "models/obj/" + path + ".mtl");
            generateGeometry(cache, root, source, obj, mtl, failures);

            ResourceLocation texture = id.withPath(path -> "textures/obj/" + path + ".png");
            for (String suffix : List.of("", "_n", "_s")){
                String textureSource = source + suffix + ".png";
                ResourceLocation textureTarget = texture.withPath(path ->
                        path.substring(0, path.length() - ".png".length()) + suffix + ".png");
                // 主贴图是必需槽位；光影贴图及各自的元数据按实际提供情况搬运。
                copy(cache, root, textureSource, textureTarget,
                        suffix.isEmpty() ? "贴图" : null, failures);
                copy(cache, root, textureSource + ".mcmeta",
                        textureTarget.withPath(path -> path + ".mcmeta"), null, failures);
            }

            existingFiles.trackGenerated(id, PackType.CLIENT_RESOURCES, ".obj", "models/obj");
            existingFiles.trackGenerated(id, PackType.CLIENT_RESOURCES, ".mtl", "models/obj");
            ResourceLocation sprite = id.withPath(path -> "obj/" + path);
            existingFiles.trackGenerated(sprite, PackType.CLIENT_RESOURCES, ".png", "textures");
            var builder = new BlockModelBuilder(id, existingFiles);
            builder.texture("texture0", sprite).texture("particle", sprite);
            builder.customLoader(ObjModelBuilder::begin)
                    .modelLocation(obj).overrideMaterialLibrary(mtl)
                    .flipV(true).automaticCulling(false).end();
            tasks.add(DataProvider.saveStable(cache, builder.toJson(),
                    root.resolve(id.getNamespace()).resolve("models/" + id.getPath() + ".json")));

            JsonObject atlasSource = new JsonObject();
            atlasSource.addProperty("type", "minecraft:single");
            atlasSource.addProperty("resource", sprite.toString());
            sprites.add(atlasSource);
        }

        // OBJ 贴图在 textures/obj 下，需显式加入方块图集供 BakedModel 取样。
        JsonObject atlas = new JsonObject();
        atlas.add("sources", sprites);
        tasks.add(DataProvider.saveStable(cache, atlas,
                root.resolve("minecraft/atlases/blocks.json")));

        // 先搬运所有可用资源，再集中报告缺失或复制失败的文件。
        if (!failures.isEmpty()){
            var exception = new IllegalStateException("OBJ 资源生成失败，共 "
                    + failures.size() + " 个文件缺失或复制失败");
            failures.forEach(exception::addSuppressed);
            tasks.add(CompletableFuture.failedFuture(exception));
        }

        return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
    }

    private void generateGeometry(CachedOutput cache, Path root, String source,
                                  ResourceLocation obj, ResourceLocation mtl, List<Exception> failures){
        try (InputStream geometry = Model.class.getClassLoader().getResourceAsStream(source + ".obj");
             InputStream materials = Model.class.getClassLoader().getResourceAsStream(source + ".mtl")){
            if (geometry == null){
                failures.add(new IllegalStateException("原始 OBJ 模型槽位缺失: " + source + ".obj"));
                return;
            }
            byte[] objBytes = geometry.readAllBytes();
            byte[] mtlBytes;
            if (materials != null){
                mtlBytes = materials.readAllBytes();
            } else {
                // 无 MTL 的单贴图导出也必须有活动材质，否则 NeoForge 不生成任何面。
                String text = new String(objBytes, StandardCharsets.UTF_8);
                var names = new LinkedHashSet<String>();
                names.add("minetale_default");
                text.lines().map(String::strip).filter(line -> line.matches("usemtl\\s+.*"))
                        .map(line -> line.split("\\s+", 2)[1]).forEach(names::add);
                StringBuilder library = new StringBuilder();
                for (String name : names){
                    library.append("newmtl ").append(name)
                            .append("\nKd 1 1 1\nmap_Kd #texture0\n\n");
                }
                mtlBytes = library.toString().getBytes(StandardCharsets.UTF_8);
                objBytes = ("usemtl minetale_default\n" + text).getBytes(StandardCharsets.UTF_8);
            }
            write(cache, root, obj, objBytes);
            write(cache, root, mtl, mtlBytes);
        } catch (IOException e){
            failures.add(new IOException("OBJ 模型生成失败: " + source, e));
        }
    }

    private void write(CachedOutput cache, Path root, ResourceLocation target, byte[] bytes) throws IOException {
        cache.writeIfNeeded(root.resolve(target.getNamespace()).resolve(target.getPath()),
                bytes, Hashing.sha1().hashBytes(bytes));
    }

    private void copy(CachedOutput cache, Path root, String source,
                      ResourceLocation target, String requiredSlot, List<Exception> failures){
        try (InputStream stream = Model.class.getClassLoader().getResourceAsStream(source)){
            if (stream == null){
                if (requiredSlot != null){
                    failures.add(new IllegalStateException("原始 OBJ " + requiredSlot
                            + "槽位缺失: " + source));
                }
                return;
            }

            byte[] bytes = stream.readAllBytes();
            cache.writeIfNeeded(
                    root.resolve(target.getNamespace()).resolve(target.getPath()),
                    bytes,
                    Hashing.sha1().hashBytes(bytes)
            );
        } catch (IOException e){
            failures.add(new IOException("OBJ 资源复制失败: " + source + " -> " + target, e));
        }
    }

    @Override
    public String getName(){
        return "MINETALE OBJ Resources";
    }
}
