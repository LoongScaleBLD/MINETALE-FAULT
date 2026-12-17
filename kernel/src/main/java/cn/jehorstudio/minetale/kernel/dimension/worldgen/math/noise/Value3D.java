package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * Hermite 插值值噪声；对有符号格点值平滑插值，适合连续低频变化。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用 sample(position) 求值或
 * field() 获取可重采样函数。 使用 Minecraft XYZ 坐标，Y 为竖直轴。 默认 scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset 在频率缩放后相加。
 */
public final class Value3D extends NoiseSource {

    public Value3D() {
        this(1, 0, null);
    }

    public Value3D(float scale, long seed, Vector3dc offset) {
        super(3, scale, seed, offset);
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.value3(x, y, z, 0, 0, 0, 0, 0, null);
    }
}
