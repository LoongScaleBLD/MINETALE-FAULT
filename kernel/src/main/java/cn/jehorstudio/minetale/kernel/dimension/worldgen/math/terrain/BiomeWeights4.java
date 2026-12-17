package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.terrain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 四类气候权重。将温度和湿度分别映射为冷热、干湿比例，返回冷干、冷湿、热干、热湿权重。 */
public final class BiomeWeights4 {
    private BiomeWeights4() {}

    public record Result(float coldDry, float coldWet, float hotDry, float hotWet) {}

    /** 参数示例：temperature/moisture 及两项 center 均为 0.5，transition=0.2；transition 为两条气候分界的过渡半宽。 */
    public static Result evaluate(
            float temperature,
            float moisture,
            float temperatureCenter,
            float moistureCenter,
            float transition) {
        double t = ToolMath.threshold(temperature, temperatureCenter, transition),
                m = ToolMath.threshold(moisture, moistureCenter, transition);
        return new Result(
                (float) ((1 - t) * (1 - m)),
                (float) ((1 - t) * m),
                (float) (t * (1 - m)),
                (float) (t * m));
    }
}
