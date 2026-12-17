package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 双层域扭曲噪声；连续移动采样位置两次，第二次位移使用一半强度。 构造时捕获配置，再用 sample(position) 求值或 field() 获取可重采样函数。 scale 控制频率，seed
 * 选择种子偏移，offset 在频率缩放后相加；默认分别为1、0和零向量。 默认 Warp Strength=1、Warp Scale=1。使用 Minecraft XYZ 坐标，Y 为竖直轴。
 * strength 控制坐标位移幅度，frequency 控制位移噪声频率。
 */
public final class DoubleWarp3D extends NoiseSource {
    private final float strength, frequency;

    public DoubleWarp3D() {
        this(1, 0, null, 1, 1);
    }

    public DoubleWarp3D(
            float scale, long seed, Vector3dc offset, float strength, float frequency) {
        super(3, scale, seed, offset);
        this.strength = strength;
        this.frequency = frequency;
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseCompositions.warp(3, true, x, y, z, strength, frequency);
    }
}
