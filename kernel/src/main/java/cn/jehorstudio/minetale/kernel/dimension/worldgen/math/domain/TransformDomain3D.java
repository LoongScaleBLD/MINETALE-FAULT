package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.domain;

import org.joml.Matrix3d;
import org.joml.Matrix3dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 三维坐标变换。依次应用逐轴缩放、XYZ 欧拉旋转和平移，将结果写入 dest。 */
public final class TransformDomain3D {
    private TransformDomain3D() {}

    /** 参数示例：scale=(1,1,1)，rotation=(0,0,0) 弧度，translation=(0,0,0)；先 X、再 Y、最后 Z 旋转。 */
    public static Vector3d evaluate(
            Vector3dc position,
            Vector3dc scale,
            Vector3dc rotation,
            Vector3dc translation,
            Vector3d dest) {
        double x = position.x() * scale.x(),
                y = position.y() * scale.y(),
                z = position.z() * scale.z();
        double cx = Math.cos(rotation.x()),
                sx = Math.sin(rotation.x()),
                cy = Math.cos(rotation.y()),
                sy = Math.sin(rotation.y()),
                cz = Math.cos(rotation.z()),
                sz = Math.sin(rotation.z());
        double y1 = cx * y - sx * z,
                z1 = sx * y + cx * z,
                x2 = cy * x + sy * z1,
                z2 = -sy * x + cy * z1;
        return dest.set(
                cz * x2 - sz * y1 + translation.x(),
                sz * x2 + cz * y1 + translation.y(),
                z2 + translation.z());
    }

    /**
     * 预计算固定旋转参数的旋转矩阵，供逐点采样复用。
     *
     * <p>矩阵与 {@link #evaluate(Vector3dc, Vector3dc, Vector3dc, Vector3dc, Vector3d)}
     * 的顺序一致：先绕 X、再绕 Y、最后绕 Z。初始化时调用一次，之后将返回值传给接收矩阵的重载。
     */
    public static Matrix3d rotationMatrix(Vector3dc rotation) {
        return new Matrix3d().rotationZYX(rotation.z(), rotation.y(), rotation.x());
    }

    /** 使用预计算旋转矩阵的逐点变换；缩放与平移仍在每次调用时提供。 */
    public static Vector3d evaluate(
            Vector3dc position,
            Vector3dc scale,
            Matrix3dc rotation,
            Vector3dc translation,
            Vector3d dest) {
        double x = position.x() * scale.x(),
                y = position.y() * scale.y(),
                z = position.z() * scale.z();
        rotation.transform(x, y, z, dest);
        return dest.add(translation);
    }
}
