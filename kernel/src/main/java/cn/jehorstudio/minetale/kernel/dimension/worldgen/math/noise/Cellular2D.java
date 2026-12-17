package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * 单元距离噪声；返回固定邻域内最近特征点距离 F1，并可读取 F2、距离差和单元值。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用
 * sample(position) 求值或 field() 获取可重采样函数。 在水平 XZ 平面采样，位置与偏移的 Y 分量不参与计算。 默认
 * scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset 在频率缩放后相加。 jitter
 * 控制格点内偏移强度，默认1并钳位[0,1]；F1/F2在固定3^维邻域内计算，EdgeApprox=F2-F1。
 */
public final class Cellular2D extends NoiseSource {
    private final float jitter;

    public Cellular2D() {
        this(1, 0, null, 1);
    }

    public Cellular2D(float scale, long seed, Vector3dc offset, float jitter) {
        super(2, scale, seed, offset);
        this.jitter = jitter;
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.cellular2(x, y, z, 0, 0, 0, 0, jitter, null);
    }

    /** 返回最近点距离 F1；dest.x 为第二近点距离 F2，dest.y 为 F2-F1，dest.z 为最近单元值。 */
    public double sampleAll(double x, double y, double z, Vector3d dest) {
        return NoiseKernels.cellular2(
                x * scale + offsetX, z * scale + offsetZ, 0, 0, 0, 0, 0, jitter, dest);
    }

    public double sampleAll(Vector3dc position, Vector3d dest) {
        return sampleAll(position.x(), position.y(), position.z(), dest);
    }
}
