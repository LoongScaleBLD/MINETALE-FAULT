package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.domain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.VectorField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 三级串联域扭曲。每一级在当前坐标重新采样向量场，再按递减幅度更新位置。 */
public final class ProgressiveWarp3D {
    private ProgressiveWarp3D() {}

    /** 参数示例：strength=0.5，gain=0.5；每级幅度乘 gain，总共三次场求值。 */
    public static Vector3d evaluate(
            Vector3dc position, VectorField field, float strength, float gain, Vector3d dest) {
        double x = position.x(), y = position.y(), z = position.z(), amplitude = strength;
        for (int i = 0; i < 3; i++) {
            Vector3d v = ToolMath.vector(field, x, y, z, dest);
            x += v.x * amplitude;
            y += v.y * amplitude;
            z += v.z * amplitude;
            amplitude *= gain;
        }
        return dest.set(x, y, z);
    }
}
