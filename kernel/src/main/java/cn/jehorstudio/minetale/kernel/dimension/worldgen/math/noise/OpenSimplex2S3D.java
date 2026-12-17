package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * OpenSimplex2S 三维噪声；累加八个 BCC 晶格角点，提供平滑变化与解析梯度。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用
 * sample(position) 求值或 field() 获取可重采样函数。 使用 Minecraft XYZ 坐标，Y 为竖直轴。 默认
 * scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset 在频率缩放后相加。
 */
public final class OpenSimplex2S3D extends NoiseSource {

    public OpenSimplex2S3D() {
        this(1, 0, null);
    }

    public OpenSimplex2S3D(float scale, long seed, Vector3dc offset) {
        super(3, scale, seed, offset);
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.opensimplex2s3(x, y, z, 0, 0, 0, 0, 0, null);
    }

    /** 将噪声对世界位置的解析梯度写入 dest，并返回 dest。 */
    public Vector3d gradient(double x, double y, double z, Vector3d dest) {
        sampleAll(x, y, z, dest);
        return dest;
    }

    public Vector3d gradient(Vector3dc position, Vector3d dest) {
        return gradient(position.x(), position.y(), position.z(), dest);
    }

    /** 单次求值返回数值，并将相对输入位置的解析梯度写入 dest。 */
    public double sampleAll(double x, double y, double z, Vector3d dest) {
        double value =
                NoiseKernels.opensimplex2s3(
                        x * scale + offsetX,
                        y * scale + offsetY,
                        z * scale + offsetZ,
                        0,
                        0,
                        0,
                        0,
                        0,
                        dest);
        dest.mul(scale);
        return value;
    }

    public double sampleAll(Vector3dc position, Vector3d dest) {
        return sampleAll(position.x(), position.y(), position.z(), dest);
    }
}
