package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

/** 未放置的模板原型；资源路径相对于 Classpath 根目录，尺寸为未经旋转的方块数。 */
public record BuildingTemplate(
        String resource,
        int width, int height, int depth
) {
    public BuildingTemplate {
        if (resource == null || resource.isBlank()) {
            throw new IllegalArgumentException("建筑模板资源路径不能为空");
        }
        if (width <= 0 || height <= 0 || depth <= 0) {
            throw new IllegalArgumentException("建筑模板尺寸必须为正数: " + resource
                    + " (" + width + ", " + height + ", " + depth + ")");
        }
    }
}
