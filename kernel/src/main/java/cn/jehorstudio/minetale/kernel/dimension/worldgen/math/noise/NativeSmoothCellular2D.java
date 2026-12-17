package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 平滑细胞噪声，对邻近随机特征点的距离作平滑最小值混合，适合圆润块状图案。 在构造器中设置频率倍率 scale、种子 seed 和坐标偏移 offset；默认分别为 1、0、零向量。 调用
 * {@code sample(x, y, z)} 获取数值，或调用 {@code field()} 将已配置的实例传给其他场工具。 二维采样使用水平 XZ 坐标和 offset 的 x/z 分量。
 * randomness 默认 1，使特征点遍布格内；取 0 时特征点位于规则格点。 smoothness 默认 0.5，控制相邻细胞的融合宽度；取 0 时得到最近特征点的距离。
 */
public final class NativeSmoothCellular2D extends NoiseSource {
    private final float randomness, smoothness;

    public NativeSmoothCellular2D() {
        this(1, 0, null, 1, 0.5f);
    }

    public NativeSmoothCellular2D(
            float scale, long seed, Vector3dc offset, float randomness, float smoothness) {
        super(2, scale, seed, offset);
        this.randomness = randomness;
        this.smoothness = smoothness;
    }

    @Override
    double noise(double x, double y, double z) {
        return NativeVoronoiKernel.smooth(
                2, (float) x, (float) y, (float) z, randomness, smoothness);
    }
}
