package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 周期 Perlin 噪声；在指定噪声空间周期上重复，适合可平铺图案。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用 sample(position) 求值或
 * field() 获取可重采样函数。 在水平 XZ 平面采样，位置与偏移的 Y 分量不参与计算。 默认 scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset 在频率缩放后相加。 period 使用噪声空间长度，默认 (16,16,16)，取绝对值、向下取整并限制至少1。
 */
public final class PeriodicPerlin2D extends NoiseSource {
    private final double periodX, periodY, periodZ;

    public PeriodicPerlin2D() {
        this(1, 0, null, null);
    }

    public PeriodicPerlin2D(float scale, long seed, Vector3dc offset, Vector3dc period) {
        super(2, scale, seed, offset);
        periodX = Math.max(1, Math.floor(Math.abs((period == null ? 16 : period.x()))));
        periodY = Math.max(1, Math.floor(Math.abs((period == null ? 16 : period.z()))));
        periodZ = Math.max(1, Math.floor(Math.abs((period == null ? 16 : period.z()))));
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.periodic_perlin2(x, y, z, periodX, periodY, periodZ, 0, 0, null);
    }
}
