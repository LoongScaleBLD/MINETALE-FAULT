package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.cave;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 双噪声管状洞穴切除。以两路噪声零等值面的交线形成空腔，返回切除后的地形密度、空腔密度及空腔遮罩。 */
public final class DualNoiseTubeCarve {
    private DualNoiseTubeCarve() {}

    public record Result(double density, double cavityDensity, float caveMask) {}

    /**
     * 参数示例：baseDensity=-1，noiseA/noiseB=0，radius=0.12，fieldScale=1，mask=1，smoothness=0；radius
     * 是双噪声值域半径。
     */
    public static Result evaluate(
            double baseDensity,
            double noiseA,
            double noiseB,
            double radius,
            double fieldScale,
            float mask,
            double smoothness) {
        double
                cavity =
                        (Math.sqrt(noiseA * noiseA + noiseB * noiseB) - Math.max(radius, 0))
                                * Math.max(fieldScale, ToolMath.EPS),
                m = ToolMath.clamp(mask),
                cut = ToolMath.smax(baseDensity, -cavity, smoothness);
        return new Result(baseDensity * (1 - m) + cut * m, cavity, (float) (cavity <= 0 ? m : 0));
    }
}
