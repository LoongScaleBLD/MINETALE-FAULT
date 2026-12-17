package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.VectorField;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * 双切向噪声；对两个标量噪声的解析梯度取叉积，构造三维流场。 构造时配置频率 scale、种子 seed、噪声空间偏移 offset 与幅度 strength，再用
 * sample(position,dest) 写入向量或 field() 获取向量场。 默认 scale=1、seed=0、offset=(0,0,0)、strength=1；offset
 * 在频率缩放后相加。 使用 Minecraft XYZ 坐标，Y 为竖直轴。 输出保留向量幅值及 scale^2 链式因子；magnitude 返回输出向量长度。
 */
public final class Bitangent3D implements VectorField {
    private final double scale, offsetX, offsetY, offsetZ;
    private final float strength;

    public Bitangent3D() {
        this(1, 0, null, 1);
    }

    public Bitangent3D(float scale, long seed, Vector3dc offset, float strength) {
        this.scale = scale;
        offsetX = (offset == null ? 0 : offset.x()) + NoiseSource.seedOffset(seed, 0);
        offsetY = (offset == null ? 0 : offset.y()) + NoiseSource.seedOffset(seed, 1);
        offsetZ = (offset == null ? 0 : offset.z()) + NoiseSource.seedOffset(seed, 2);
        this.strength = strength;
    }

    @Override
    public Vector3d sample(double x, double y, double z, Vector3d dest) {
        NoiseCompositions.vector(
                3,
                true,
                x * scale + offsetX,
                y * scale + offsetY,
                z * scale + offsetZ,
                strength * scale * scale,
                dest);
        return dest;
    }

    public VectorField field() {
        return this;
    }

    /** 返回向量长度，同时将向量写入调用方提供的工作向量。 */
    public double magnitude(Vector3dc position, Vector3d dest) {
        return sample(position, dest).length();
    }
}
