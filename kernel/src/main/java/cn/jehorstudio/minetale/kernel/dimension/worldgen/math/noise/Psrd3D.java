package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * 可旋转、可平铺的单纯形噪声；同时提供数值和解析梯度。 构造时配置频率 scale、种子 seed 和噪声空间偏移 offset，再用 sample(position) 求值或 field()
 * 获取可重采样函数。 使用 Minecraft XYZ 坐标，Y 为竖直轴。 默认 scale=1、seed=0、offset=(0,0,0)；seed 经 SplitMix64 混合生成坐标偏移，offset
 * 在频率缩放后相加。 period 使用噪声空间长度，默认 (0,0,0)，非正数关闭该轴周期；各轴周期取整数并限制最大289。 rotation 控制梯度旋转角，默认 0 弧度；gradient
 * 返回包含 scale 链式因子的世界坐标梯度。
 */
public final class Psrd3D extends NoiseSource {
    private final double periodX, periodY, periodZ;
    private final float rotation;

    public Psrd3D() {
        this(1, 0, null, null, 0);
    }

    public Psrd3D(float scale, long seed, Vector3dc offset, Vector3dc period, float rotation) {
        super(3, scale, seed, offset);
        periodX = Math.max(0, Math.min(289, Math.floor((period == null ? 0 : period.x()))));
        periodY = Math.max(0, Math.min(289, Math.floor((period == null ? 0 : period.y()))));
        periodZ = Math.max(0, Math.min(289, Math.floor((period == null ? 0 : period.z()))));
        this.rotation = rotation;
    }

    @Override
    double noise(double x, double y, double z) {
        return NoiseKernels.psrd3(x, y, z, periodX, periodY, periodZ, rotation, 0, null);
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
                NoiseKernels.psrd3(
                        x * scale + offsetX,
                        y * scale + offsetY,
                        z * scale + offsetZ,
                        periodX,
                        periodY,
                        periodZ,
                        rotation,
                        0,
                        dest);
        dest.mul(scale);
        return value;
    }

    public double sampleAll(Vector3dc position, Vector3d dest) {
        return sampleAll(position.x(), position.y(), position.z(), dest);
    }
}
