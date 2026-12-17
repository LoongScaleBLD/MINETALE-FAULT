package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * 单元距离噪声；返回固定邻域内最近特征点距离 F1，并可读取 F2、距离差和单元值。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用
 * sample(position) 求值或 field() 获取可重采样函数。 使用 Minecraft XYZ 坐标，Y 为竖直轴。 默认
 * scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset 在频率缩放后相加。 jitter
 * 控制格点内偏移强度，默认1并钳位[0,1]；F1/F2在固定3^维邻域内计算，EdgeApprox=F2-F1。
 */
public final class Cellular3D extends NoiseSource {
    private final float jitter;

    public Cellular3D() {
        this(1, 0, null, 1);
    }

    public Cellular3D(float scale, long seed, Vector3dc offset, float jitter) {
        super(3, scale, seed, offset);
        this.jitter = jitter;
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.cellular3(x, y, z, 0, 0, 0, 0, jitter, null);
    }

    /** 返回最近点距离 F1；dest.x 为第二近点距离 F2，dest.y 为 F2-F1，dest.z 为最近单元值。 */
    public double sampleAll(double x, double y, double z, Vector3d dest) {
        return NoiseKernels.cellular3(
                x * scale + offsetX,
                y * scale + offsetY,
                z * scale + offsetZ,
                0,
                0,
                0,
                0,
                jitter,
                dest);
    }

    public double sampleAll(Vector3dc position, Vector3d dest) {
        return sampleAll(position.x(), position.y(), position.z(), dest);
    }
}
