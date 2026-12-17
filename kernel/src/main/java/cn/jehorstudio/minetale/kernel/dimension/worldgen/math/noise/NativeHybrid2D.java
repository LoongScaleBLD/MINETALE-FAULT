package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 混合多重分形噪声，按前一频段的信号强度加权下一频段，适合不均匀的山地起伏。 在构造器中设置频率倍率 scale、种子 seed 和坐标偏移 offset；默认分别为 1、0、零向量。 调用
 * {@code sample(x, y, z)} 获取数值，或调用 {@code field()} 将已配置的实例传给其他场工具。 二维采样使用水平 XZ 坐标和 offset 的 x/z 分量。
 * detail 控制频段数量，默认 4 表示基础频段加四层细节，小数部分平滑补入下一层。 roughness 默认 0.5，表示每层振幅减半；lacunarity 默认 2，表示每层频率加倍。
 * fractalOffset 默认 1，用于抬高每层信号并控制地形累积强度。 gain 默认 1，控制当前层信号对后续层权重的影响。
 */
public final class NativeHybrid2D extends NoiseSource {
    private final float detail, roughness, lacunarity, fractalOffset, gain;

    public NativeHybrid2D() {
        this(1, 0, null, 4, 0.5f, 2, 1, 1);
    }

    public NativeHybrid2D(
            float scale,
            long seed,
            Vector3dc offset,
            float detail,
            float roughness,
            float lacunarity,
            float fractalOffset,
            float gain) {
        super(2, scale, seed, offset);
        this.detail = detail;
        this.roughness = roughness;
        this.lacunarity = lacunarity;
        this.fractalOffset = fractalOffset;
        this.gain = gain;
    }

    @Override
    double noise(double x, double y, double z) {
        return NativeFractalKernel.sample(
                3,
                2,
                (float) x,
                (float) y,
                (float) z,
                detail,
                roughness,
                lacunarity,
                fractalOffset,
                gain);
    }
}
