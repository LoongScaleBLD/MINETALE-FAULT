package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

import java.util.Objects;

/** 坐标为旋转后包围盒的最小角，尺寸为旋转后的方块数*/
public record BuildingBox(
        BuildingTemplate resource,
        int x, int y, int z,
        Rotation rotation
) {
    public BuildingBox {
        Objects.requireNonNull(resource, "建筑模板不能为空");
        Objects.requireNonNull(rotation, "建筑旋转不能为空");
        boolean swap = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        // 包围盒最大坐标用世界坐标类型表示。
        Math.addExact(x, (swap ? resource.depth() : resource.width()) - 1);
        Math.addExact(y, resource.height() - 1);
        Math.addExact(z, (swap ? resource.width() : resource.depth()) - 1);
    }

    public int width() {
        return swapsAxes() ? resource.depth() : resource.width();
    }

    public int height() {
        return resource.height();
    }

    public int depth() {
        return swapsAxes() ? resource.width() : resource.depth();
    }

    private boolean swapsAxes() {
        return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
    }
}
