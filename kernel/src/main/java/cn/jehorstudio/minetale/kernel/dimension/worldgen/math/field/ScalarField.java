package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field;

import org.joml.Vector3dc;

/**
 * 根据世界位置计算一个标量，可表示高度、密度、温度或遮罩。
 *
 * <p>使用 Lambda 组合场，例如 {@code (x, y, z) -> y - 64} 表示以 Y=64 为表面的密度。 坐标按 Minecraft 的 X、Y、Z 顺序传入，二维场使用
 * XZ 水平面。
 */
@FunctionalInterface
public interface ScalarField {
    ScalarField ZERO = (x, y, z) -> 0.0;

    /** 在世界坐标 (x, y, z) 处计算数值。 */
    double sample(double x, double y, double z);

    /** 在 position 指定的世界位置计算数值。 */
    default double sample(Vector3dc position) {
        return sample(position.x(), position.y(), position.z());
    }
}
