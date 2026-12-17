package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.domain;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 向量域偏移。将已求值的偏移乘以 strength 后加到位置，结果写入 dest。 */
public final class VectorDomainWarp {
    private VectorDomainWarp() {}

    /** 参数示例：warpVector=(0,0,0)，strength=1；偏移向量使用坐标单位。 */
    public static Vector3d evaluate(
            Vector3dc position, Vector3dc warpVector, float strength, Vector3d dest) {
        return dest.set(
                position.x() + warpVector.x() * strength,
                position.y() + warpVector.y() * strength,
                position.z() + warpVector.z() * strength);
    }
}
