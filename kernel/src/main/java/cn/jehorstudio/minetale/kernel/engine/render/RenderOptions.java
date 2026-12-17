package cn.jehorstudio.minetale.kernel.engine.render;

import java.util.Objects;

public record RenderOptions(AntiAliasing antiAliasing, Reflection reflection, float reflectionScale,
                            boolean radiosity, FogOptions fog) {
    public enum AntiAliasing { OFF, SMAA, DTAA }

    public RenderOptions(boolean smaa, Reflection reflection, float reflectionScale,
                         boolean radiosity, FogOptions fog) {
        this(smaa ? AntiAliasing.SMAA : AntiAliasing.OFF, reflection, reflectionScale, radiosity, fog);
    }

    public boolean smaa() { return antiAliasing == AntiAliasing.SMAA; }
    public boolean dtaa() { return antiAliasing == AntiAliasing.DTAA; }

    public enum Reflection { RT, OFF }
    /** 体积雾的初始视线间距和长边采样上限，明显边界在输出像素处单独积分。 */
    public record FogOptions(int sampleSpacing, int maxLongEdge) {
        public FogOptions {
            if (sampleSpacing < 1 || maxLongEdge < 1) throw new IllegalArgumentException("体积雾采样尺寸须为正");
        }
    }

    public RenderOptions {
        Objects.requireNonNull(antiAliasing);
        Objects.requireNonNull(reflection);
        Objects.requireNonNull(fog);
        if (!(reflectionScale > 0 && reflectionScale <= 1)) {
            throw new IllegalArgumentException("反射比例超出范围");
        }
    }

    public static RenderOptions defaults() {
        return new RenderOptions(AntiAliasing.DTAA, Reflection.RT, 0.5f, true, new FogOptions(4, 480));
    }

    public boolean trace() { return reflection == Reflection.RT; }
}
