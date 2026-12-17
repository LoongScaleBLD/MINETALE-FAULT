package cn.jehorstudio.minetale.lib.model.geckolib;

import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import com.google.common.hash.Hashing;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** 将 Kernel 的角色模型资源复制到 GeckoLib 4 的默认实体资源目录。 */
public class GeckolibResourceDatagen implements DataProvider {
    private final PackOutput output;

    public GeckolibResourceDatagen(PackOutput output){
        this.output=output;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache){
        Path root = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK);
        List<Exception> failures = new ArrayList<>();

        for (Model.Geckolib model : Model.Geckolib.values()){
            ResourceLocation id = ResourceLocation.parse(model.getModelID());
            String name = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
            String source = "assets/model/geckolib/" + id.getPath() + "/" + name;
            var geoModel = new DefaultedEntityGeoModel<GeoAnimatable>(id);

            copy(cache, root, source + ".geo.json",
                    geoModel.buildFormattedModelPath(id), "模型", failures);
            copy(cache, root, source + ".animation.json",
                    geoModel.buildFormattedAnimationPath(id), "动画", failures);

            ResourceLocation texture = geoModel.buildFormattedTexturePath(id);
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
        }

        // 先搬运所有可用资源，再集中报告缺失或复制失败的文件。
        if (!failures.isEmpty()){
            var exception = new IllegalStateException("GeckoLib 资源生成失败，共 "
                    + failures.size() + " 个文件缺失或复制失败");
            failures.forEach(exception::addSuppressed);
            return CompletableFuture.failedFuture(exception);
        }

        return CompletableFuture.completedFuture(null);
    }

    private void copy(CachedOutput cache, Path root, String source,
                      ResourceLocation target, String requiredSlot, List<Exception> failures){
        try (InputStream stream = Model.class.getClassLoader().getResourceAsStream(source)){
            if (stream == null){
                if (requiredSlot != null){
                    failures.add(new IllegalStateException("原始 GeckoLib " + requiredSlot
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
            failures.add(new IOException("GeckoLib 资源复制失败: " + source + " -> " + target, e));
        }
    }

    @Override
    public String getName(){
        return "MINETALE GeckoLib Resources";
    }
}
