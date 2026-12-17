package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3dc;
import org.joml.Vector3f;

/**
 * 定向带状噪声，将局部振荡信号叠加为条纹与纤维状图案，并提供相位和强度。 在构造器中设置频率倍率 scale、种子 seed 和坐标偏移 offset；默认分别为 1、0、零向量。 调用
 * {@code sample(x, y, z)} 获取数值，或调用 {@code field()} 将已配置的实例传给其他场工具。 三维采样使用世界 XYZ 坐标，Y 为高度。 frequency
 * 默认 2，控制局部条纹密度；anisotropy 默认 1，表示统一方向，取 0 时随机分散方向。 orientation 默认 (1,0,0)，指定条纹振荡方向，求值时归一化。 调用
 * phase 获取 [0,1] 相位，intensity 获取相量强度，sampleAll 一次计算三项输出。
 */
public final class NativeGabor3D extends NoiseSource {
    private final float frequency, anisotropy;
    private final float orientationX, orientationY, orientationZ;

    public NativeGabor3D() {
        this(1, 0, null, 2, 1, null);
    }

    public NativeGabor3D(
            float scale,
            long seed,
            Vector3dc offset,
            float frequency,
            float anisotropy,
            Vector3dc orientation) {
        super(3, scale, seed, offset);
        this.frequency = frequency;
        this.anisotropy = anisotropy;
        orientationX = orientation == null ? 1 : (float) orientation.x();
        orientationY = orientation == null ? 0 : (float) orientation.y();
        orientationZ = orientation == null ? 0 : (float) orientation.z();
    }

    @Override
    double noise(double x, double y, double z) {
        return evaluate(x, y, z, 0, null);
    }

    private float evaluate(double x, double y, double z, int output, Vector3f dest) {
        return NativeGaborKernel.sample(
                3,
                (float) x,
                (float) y,
                (float) z,
                frequency,
                anisotropy,
                orientationX,
                orientationY,
                orientationZ,
                output,
                dest);
    }

    /** 返回采样点的相位，范围为 [0,1]。 */
    public float phase(double x, double y, double z) {
        return evaluate(x * scale + offsetX, y * scale + offsetY, z * scale + offsetZ, 1, null);
    }

    public float phase(Vector3dc position) {
        return phase(position.x(), position.y(), position.z());
    }

    /** 返回采样点的归一化复数相量强度。 */
    public float intensity(double x, double y, double z) {
        return evaluate(x * scale + offsetX, y * scale + offsetY, z * scale + offsetZ, 2, null);
    }

    public float intensity(Vector3dc position) {
        return intensity(position.x(), position.y(), position.z());
    }

    /** 一次采样将数值、相位、强度分别写入 dest.x、dest.y、dest.z，并返回 dest。 */
    public Vector3f sampleAll(double x, double y, double z, Vector3f dest) {
        java.util.Objects.requireNonNull(dest, "dest");
        evaluate(x * scale + offsetX, y * scale + offsetY, z * scale + offsetZ, 0, dest);
        return dest;
    }

    public Vector3f sampleAll(Vector3dc position, Vector3f dest) {
        return sampleAll(position.x(), position.y(), position.z(), dest);
    }
}
