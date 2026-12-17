package cn.jehorstudio.minetale.lib.item.datagen;

import cn.jehorstudio.minetale.kernel.lib.item.ItemPrototype;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import com.google.common.hash.Hashing;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class ItemResourceProvider implements DataProvider {
    private final PackOutput output;

    public ItemResourceProvider(PackOutput output){
        this.output=output;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache){
        Path root = output.getOutputFolder(
                PackOutput.Target.RESOURCE_PACK
        );

        List<CompletableFuture<?>> tasks = new ArrayList<>();

        for (ItemPrototype prototype: ItemRegistry.all()){
            if (prototype.TEXTURE_PATH==null) continue;

            ResourceLocation id = ResourceLocation.parse(prototype.ID);

            Path directory = root.resolve(id.getNamespace());

            //从Kernel复制原始贴图
            Path texturePath = directory.resolve("textures/item")
                    .resolve(id.getPath()+".png");

            try(InputStream stream = ItemRegistry.class
                    .getClassLoader()
                    .getResourceAsStream(prototype.TEXTURE_PATH)) {
                if (stream==null){
                    throw new IllegalStateException("原始贴图丢失: " + prototype.TEXTURE_PATH);
                }

                byte[] bytes = stream.readAllBytes();

                cache.writeIfNeeded(
                        texturePath,
                        bytes,
                        Hashing.sha1().hashBytes(bytes)
                );
            } catch (IOException e){
                throw new UncheckedIOException(e);
            }

            JsonObject textures = new JsonObject();
            textures.addProperty(
                    "layer0",
                    id.getNamespace()+":item/" + id.getPath()
            );

            JsonObject model = new JsonObject();
            model.addProperty("parent", "minecraft:item/generated");
            model.add("textures", textures);
            if (prototype.textureScale != 1) {
                model.add("display", scaledDisplay(prototype.textureScale));
            }

            Path modelPath = directory.resolve("models/item")
                    .resolve(id.getPath()+".json");

            tasks.add(DataProvider.saveStable(
                    cache,model,modelPath
            ));
        }

        return CompletableFuture.allOf(
                tasks.toArray(CompletableFuture[]::new)
        );
    }

    @Override
    public String getName(){
        return "MINETALE Item Resources";
    }

    private static JsonObject scaledDisplay(float scale) {
        try (InputStream stream = ItemResourceProvider.class.getClassLoader()
                .getResourceAsStream("assets/minecraft/models/item/generated.json")) {
            if (stream == null) {
                throw new IllegalStateException("原版物品模型丢失: minecraft:item/generated");
            }
            JsonObject original = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("display");
            JsonObject display = new JsonObject();
            for (String context : List.of("gui", "firstperson_righthand", "firstperson_lefthand",
                    "thirdperson_righthand", "thirdperson_lefthand")) {
                String source = context.replace("lefthand", "righthand");
                JsonObject transform = original.has(source)
                        ? original.getAsJsonObject(source).deepCopy() : new JsonObject();
                JsonArray originalScale = transform.getAsJsonArray("scale");
                JsonArray scaled = new JsonArray();
                for (int axis = 0; axis < 3; axis++) {
                    scaled.add((originalScale == null ? 1 : originalScale.get(axis).getAsFloat()) * scale);
                }
                transform.add("scale", scaled);
                display.add(context, transform);
            }
            return display;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
