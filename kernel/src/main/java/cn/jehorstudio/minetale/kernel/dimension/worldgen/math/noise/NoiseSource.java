package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;

import org.joml.Vector3dc;

/**
 * 捕获噪声频率、种子与偏移，并将世界位置转换为噪声采样坐标；二维使用水平 XZ 平面。
 *
 * <p>种子使用 64 位 {@code long}，通过 SplitMix64 混合后生成各坐标轴的偏移
 */
abstract class NoiseSource implements ScalarField {
    private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;
    private static final double OFFSET_RANGE = 289.0;

    private static final double UNIT_53 = 0x1.0p-53;

    final double scale, offsetX, offsetY, offsetZ;
    final int dimension;

    NoiseSource(int dimension, float scale, long seed, Vector3dc offset) {
        this.dimension = dimension;
        this.scale = scale;
        offsetX = (offset == null ? 0 : offset.x()) + seedOffset(seed, 0);
        offsetY = (offset == null ? 0 : offset.y()) + seedOffset(seed, 1);
        offsetZ = (offset == null ? 0 : offset.z()) + seedOffset(seed, 2);
    }

    static double modulo(double x, double divisor) {
        return x - Math.floor(x / divisor) * divisor;
    }

    private static long splitMix64(long state) {
        state += GOLDEN_GAMMA;
        state = (state ^ (state >>> 30)) * 0xBF58476D1CE4E5B9L;
        state = (state ^ (state >>> 27)) * 0x94D049BB133111EBL;
        return state ^ (state >>> 31);
    }

    /**
     * 将 64 位种子混合为某个坐标轴的噪声空间偏移。
     *
     * <p>三个轴使用独立的 SplitMix64 序列，取 53 位尾数映射到 {@code [0, 289)}
     */
    static double seedOffset(long seed, int axis) {
        long mixed = splitMix64(seed + GOLDEN_GAMMA * (axis + 1L));
        double unit = (mixed >>> 11) * UNIT_53;
        return unit * OFFSET_RANGE;
    }

    @Override
    public final double sample(double x, double y, double z) {
        return dimension == 2
                ? noise(x * scale + offsetX, z * scale + offsetZ, 0)
                : noise(x * scale + offsetX, y * scale + offsetY, z * scale + offsetZ);
    }

    abstract double noise(double x, double y, double z);

    /** 返回可按世界 XYZ 坐标重新采样的标量场。 */
    public final ScalarField field() {
        return this;
    }
}
