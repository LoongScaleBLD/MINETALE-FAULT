package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 细胞边界距离，返回采样点到最近 Voronoi 分界面的距离，适合裂缝与网格状遮罩。 在构造器中设置频率倍率 scale、种子 seed 和坐标偏移 offset；默认分别为 1、0、零向量。
 * 调用 {@code sample(x, y, z)} 获取数值，或调用 {@code field()} 将已配置的实例传给其他场工具。 二维采样使用水平 XZ 坐标和 offset 的 x/z
 * 分量。 randomness 默认 1，使特征点遍布格内；取 0 时特征点位于规则格点。
 */
public final class NativeEdge2D extends NoiseSource {
    private final float randomness;

    public NativeEdge2D() {
        this(1, 0, null, 1);
    }

    public NativeEdge2D(float scale, long seed, Vector3dc offset, float randomness) {
        super(2, scale, seed, offset);
        this.randomness = randomness;
    }

    @Override
    double noise(double x, double y, double z) {
        return NativeVoronoiKernel.edge(2, (float) x, (float) y, (float) z, randomness);
    }
}
