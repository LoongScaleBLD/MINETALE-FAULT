package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.cave;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 团块洞穴切除。将超过阈值的噪声区域转为空腔，从负内正外的基础密度中减去，返回地形密度、空腔密度及空腔遮罩。 */
public final class BlobCaveCarve {
    private BlobCaveCarve() {}

    public record Result(double density, double cavityDensity, float caveMask) {}

    /**
     * 参数示例：baseDensity=-1，noise=0，threshold=0.4，fieldScale=1，mask=1，smoothness=0；fieldScale
     * 将噪声幅值转换成密度单位。
     */
    public static Result evaluate(
            double baseDensity,
            double noise,
            double threshold,
            double fieldScale,
            float mask,
            double smoothness) {
        double cavity = (threshold - noise) * Math.max(fieldScale, ToolMath.EPS),
                m = ToolMath.clamp(mask),
                cut = ToolMath.smax(baseDensity, -cavity, smoothness);
        return new Result(baseDensity * (1 - m) + cut * m, cavity, (float) (cavity <= 0 ? m : 0));
    }
}
