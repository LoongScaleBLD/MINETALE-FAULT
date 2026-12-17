package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** 保存资源引用和原始尺寸 */
public final class BuildingLibrary {
    private static final String INDEX = "assets/building/templates.index";
    private final List<BuildingTemplate> templates;

    private BuildingLibrary(List<BuildingTemplate> templates) {
        this.templates = List.copyOf(templates);
    }

    public List<BuildingTemplate> templates() {
        return templates;
    }

    static BuildingLibrary load() {
        List<BuildingTemplate> templates = new ArrayList<>();
        HashSet<String> resources = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(open(INDEX), StandardCharsets.UTF_8))) {
            String resource;
            while ((resource = reader.readLine()) != null) {
                if (resource.isBlank()) continue;
                if (!resource.startsWith("assets/building/") || !resource.endsWith(".nbt")
                        || resource.contains("\\") || resource.contains("/../") || !resources.add(resource)) {
                    throw new IOException("非法或重复的模板索引项: " + resource);
                }
                try (InputStream input = open(resource)) {
                    templates.add(NBTMetadataReader.read(resource, input));
                } catch (IOException | IllegalArgumentException e) {
                    String reason = e instanceof EOFException ? "NBT 数据截断" : e.getMessage();
                    throw new IOException("建筑模板加载失败: " + resource + "，" + reason, e);
                }
            }
            return new BuildingLibrary(templates);
        } catch (IOException e) {
            throw new IllegalStateException("建筑资源初始化失败（索引 " + INDEX + "）: " + e.getMessage(), e);
        }
    }

    private static InputStream open(String resource) throws IOException {
        InputStream input = BuildingLibrary.class.getResourceAsStream("/" + resource);
        if (input == null) throw new IOException("Classpath 资源不存在: " + resource);
        return input;
    }
}
