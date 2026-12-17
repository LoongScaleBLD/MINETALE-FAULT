package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * 根据世界位置计算向量，可表示流向、位移或梯度。
 *
 * <p>坐标和向量分量均按 Minecraft 的 X、Y、Z 顺序。通过 dest 复用输出对象， 例如 {@code (x, y, z, dest) -> dest.set(1, 0, 0)}
 * 表示沿正 X 方向的常量场。
 */
@FunctionalInterface
public interface VectorField {
    VectorField ZERO = (x, y, z, dest) -> dest.zero();

    /** 在世界坐标处求值，写入并返回 dest；并发采样时为每个调用提供独立目标。 */
    Vector3d sample(double x, double y, double z, Vector3d dest);

    /** 在 position 处求值，把向量写入 dest 并返回 dest。 */
    default Vector3d sample(Vector3dc position, Vector3d dest) {
        return sample(position.x(), position.y(), position.z(), dest);
    }
}
