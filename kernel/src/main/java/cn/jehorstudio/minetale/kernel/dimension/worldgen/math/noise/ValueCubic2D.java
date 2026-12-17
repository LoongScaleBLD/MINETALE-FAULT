package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 三次插值值噪声；每轴使用四个格点，生成平滑的有符号变化。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用 sample(position) 求值或 field()
 * 获取可重采样函数。 在水平 XZ 平面采样，位置与偏移的 Y 分量不参与计算。 默认 scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset
 * 在频率缩放后相加。
 */
public final class ValueCubic2D extends NoiseSource {

    public ValueCubic2D() {
        this(1, 0, null);
    }

    public ValueCubic2D(float scale, long seed, Vector3dc offset) {
        super(2, scale, seed, offset);
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.value_cubic2(x, y, z, 0, 0, 0, 0, 0, null);
    }
}
