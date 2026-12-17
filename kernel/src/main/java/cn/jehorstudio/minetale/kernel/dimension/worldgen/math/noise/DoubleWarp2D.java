package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 双层域扭曲噪声；连续移动采样位置两次，第二次位移使用一半强度。 构造时捕获配置，再用 sample(position) 求值或 field() 获取可重采样函数。 scale 控制频率，seed
 * 选择种子偏移，offset 在频率缩放后相加；默认分别为1、0和零向量。 默认 Warp Strength=1、Warp Scale=1。使用水平 XZ 坐标，位置与偏移的 Y 分量不参与计算。
 * strength 控制坐标位移幅度，frequency 控制位移噪声频率。
 */
public final class DoubleWarp2D extends NoiseSource {
    private final float strength, frequency;

    public DoubleWarp2D() {
        this(1, 0, null, 1, 1);
    }

    public DoubleWarp2D(
            float scale, long seed, Vector3dc offset, float strength, float frequency) {
        super(2, scale, seed, offset);
        this.strength = strength;
        this.frequency = frequency;
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseCompositions.warp(2, true, x, y, z, strength, frequency);
    }
}
