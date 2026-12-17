package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.density;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 周期地层遮罩。沿 axis 投影位置，以 spacing 设置周期、duty 设置层厚比例；零 axis 使用 Y 轴。 */
public final class StrataBands3D {
    private StrataBands3D() {}

    /** 参数示例：axis=(0,1,0)，spacing=1，phase=0，duty=0.5，softness=0.05；phase 和 softness 使用周期圈数。 */
    public static float evaluate(
            Vector3dc position,
            Vector3dc axis,
            double spacing,
            double phase,
            float duty,
            float softness) {
        double len = ToolMath.length(axis.x(), axis.y(), axis.z());
        double projection =
                len < ToolMath.EPS
                        ? position.y()
                        : (position.x() * axis.x()
                                        + position.y() * axis.y()
                                        + position.z() * axis.z())
                                / len;
        double q = projection / ToolMath.safe(spacing) + phase,
                f = q + .5 - Math.floor(q + .5),
                d = Math.abs(f - .5),
                fraction = ToolMath.clamp(duty);
        if (fraction == 0) return 0;
        if (fraction == 1) return 1;
        return (float) (1 - ToolMath.threshold(d, fraction * .5, ToolMath.clamp(softness) * .5));
    }
}
