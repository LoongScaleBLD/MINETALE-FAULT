package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 流动分形噪声；旋转各层梯度，并用梯度反馈移动下一层采样位置。 构造时捕获配置，再用 sample(position) 求值或 field() 获取可重采样函数。 scale 控制频率，seed
 * 选择种子偏移，offset 在频率缩放后相加；默认分别为1、0和零向量。 默认
 * Octaves=4（钳位1..8）、Lacunarity=2、Roughness=0.5（钳位0..1）、Rotation=0弧度、Flow Strength=0.25。使用水平 XZ
 * 坐标，位置与偏移的 Y 分量不参与计算。 octaves 控制层数，lacunarity 是相邻层频率比，roughness 是相邻层振幅比。 rotation
 * 为梯度旋转弧度，flowStrength 控制各层梯度反馈位移。
 */
public final class Flow2D extends NoiseSource {
    private final int octaves;
    private final float lacunarity, roughness;
    private final float rotation, flowStrength;

    public Flow2D() {
        this(1, 0, null, 4, 2, 0.5f, 0, 0.25f);
    }

    public Flow2D(
            float scale,
            long seed,
            Vector3dc offset,
            int octaves,
            float lacunarity,
            float roughness,
            float rotation,
            float flowStrength) {
        super(2, scale, seed, offset);
        this.octaves = octaves;
        this.lacunarity = lacunarity;
        this.roughness = roughness;
        this.rotation = rotation;
        this.flowStrength = flowStrength;
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseCompositions.fractal(
                2, 4, x, y, z, octaves, lacunarity, roughness, 2, rotation, flowStrength);
    }
}
