package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.domain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 三维重复域。返回周期内局部坐标及向下取整的整数格子编号，两个结果向量使用调用方目标。 */
public final class RepeatDomain3D {
    private RepeatDomain3D() {}

    public record Result(Vector3d localPosition, Vector3d cellId) {}

    /** 参数示例：period=(1,1,1)，单位与坐标一致；两个输出目标必须是不同对象。 */
    public static Result evaluate(
            Vector3dc position, Vector3dc period, Vector3d localDest, Vector3d cellDest) {
        if (localDest == cellDest) throw new IllegalArgumentException("输出向量必须不同");
        double lx = ToolMath.safe(period.x()),
                ly = ToolMath.safe(period.y()),
                lz = ToolMath.safe(period.z());
        double x = position.x(),
                y = position.y(),
                z = position.z(),
                cx = Math.floor(x / lx),
                cy = Math.floor(y / ly),
                cz = Math.floor(z / lz);
        localDest.set(x - cx * lx, y - cy * ly, z - cz * lz);
        return new Result(localDest, cellDest.set(cx, cy, cz));
    }
}
