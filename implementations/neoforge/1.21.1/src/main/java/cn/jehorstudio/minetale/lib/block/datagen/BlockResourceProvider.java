package cn.jehorstudio.minetale.lib.block.datagen;

import cn.jehorstudio.minetale.kernel.lib.block.BlockRegistry;
import com.google.common.hash.Hashing;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;

public final class BlockResourceProvider implements DataProvider {
    private final PackOutput output;

    public BlockResourceProvider(PackOutput output) {
        this.output = output;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        Path root = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK);
        var tasks = new ArrayList<CompletableFuture<?>>();
        for (var prototype : BlockRegistry.all()) {
            if (!prototype.common) continue;
            var id = ResourceLocation.parse(prototype.ID);
            // Kernel 普通方块贴图按 ID 路径命名，包含子目录。
            String texturePath = "assets/texture/material/" + id.getPath() + ".png";
            Path directory = root.resolve(id.getNamespace());
            try (InputStream stream = BlockRegistry.class.getClassLoader()
                    .getResourceAsStream(texturePath)) {
                if (stream == null) throw new IllegalStateException("丢失贴图: " + texturePath);
                byte[] bytes = stream.readAllBytes();
                cache.writeIfNeeded(directory.resolve("textures/block/" + id.getPath() + ".png"),
                        bytes, Hashing.sha1().hashBytes(bytes));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            JsonObject textures = new JsonObject();
            textures.addProperty("all", id.getNamespace() + ":block/" + id.getPath());
            JsonObject model = new JsonObject();
            model.addProperty("parent", "minecraft:block/cube_all");
            model.add("textures", textures);
            if (prototype.cutout) model.addProperty("render_type", "minecraft:cutout_mipped");
            tasks.add(DataProvider.saveStable(cache, model,
                    directory.resolve("models/block/" + id.getPath() + ".json")));

            JsonObject item = new JsonObject();
            item.addProperty("parent", id.getNamespace() + ":block/" + id.getPath());
            tasks.add(DataProvider.saveStable(cache, item,
                    directory.resolve("models/item/" + id.getPath() + ".json")));

            String modelId = id.getNamespace() + ":block/" + id.getPath();
            JsonObject variants = new JsonObject();
            if (prototype.scrambled) {
                JsonObject mirrored = model.deepCopy();
                mirrored.addProperty("parent", "minecraft:block/cube_mirrored_all");
                tasks.add(DataProvider.saveStable(cache, mirrored,
                        directory.resolve("models/block/" + id.getPath() + "_mirrored.json")));

                // 与原版石头一致：普通/镜像模型，各以 0°、180° 等权随机显示。
                JsonArray choices = new JsonArray();
                for (int rotation : new int[]{0, 180}) {
                    choices.add(variant(modelId, rotation));
                    choices.add(variant(modelId + "_mirrored", rotation));
                }
                variants.add("", choices);
            } else {
                variants.add("", variant(modelId, 0));
            }
            JsonObject state = new JsonObject();
            state.add("variants", variants);
            tasks.add(DataProvider.saveStable(cache, state,
                    directory.resolve("blockstates/" + id.getPath() + ".json")));
        }
        return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
    }

    private static JsonObject variant(String model, int rotation) {
        JsonObject variant = new JsonObject();
        variant.addProperty("model", model);
        if (rotation != 0) variant.addProperty("y", rotation);
        return variant;
    }

    @Override
    public String getName() {
        return "MINETALE Block Resources";
    }
}
