package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;

/**
 * 格点白噪声；每个单位格点返回固定的 [0,1] 值，适合离散随机属性。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用 sample(position) 求值或
 * field() 获取可重采样函数。 使用 Minecraft XYZ 坐标，Y 为竖直轴。 默认 scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset 在频率缩放后相加。
 */
public final class Hash3D extends NoiseSource {

    public Hash3D() {
        this(1, 0, null);
    }

    public Hash3D(float scale, long seed, Vector3dc offset) {
        super(3, scale, seed, offset);
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.hash3(x, y, z, 0, 0, 0, 0, 0, null);
    }
}
