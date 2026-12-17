package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 单层梯度噪声，通过平滑插值生成连续的有符号起伏，适合基础地形高度或密度。 在构造器中设置频率倍率 scale、种子 seed 和坐标偏移 offset；默认分别为 1、0、零向量。 调用
 * {@code sample(x, y, z)} 获取数值，或调用 {@code field()} 将已配置的实例传给其他场工具。 二维采样使用水平 XZ 坐标和 offset 的 x/z 分量。
 */
public final class NativePerlin2D extends NoiseSource {

    public NativePerlin2D() {
        this(1, 0, null);
    }

    public NativePerlin2D(float scale, long seed, Vector3dc offset) {
        super(2, scale, seed, offset);
    }

    @Override
    double noise(double x, double y, double z) {
        return NativeFractalKernel.sample(0, 2, (float) x, (float) y, (float) z, 0, 0, 0, 0, 0);
    }
}
