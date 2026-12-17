package cn.jehorstudio.minetale.kernel.engine.actor.collision;

import org.joml.Matrix4dc;
import org.joml.Vector3d;

/**碰撞盒的基础数据结构*/
final class Box {
    public final Vector3d center, x, y, z, radius;
    public final boolean flat;

    public Box(Vector3d center, Vector3d x, Vector3d y, Vector3d z, boolean flat){
        this.center=center;
        this.x=x;
        this.y=y;
        this.z=z;
        this.flat=flat;

        radius = new Vector3d(
                Math.abs(x.x) + Math.abs(y.x) + Math.abs(z.x),
                Math.abs(x.y) + Math.abs(y.y) + Math.abs(z.y),
                Math.abs(x.z) + Math.abs(y.z) + Math.abs(z.z)
        );
    }

    public static Box unit(){
        return new Box(
                new Vector3d(),
                new Vector3d(.5, 0, 0),
                new Vector3d(0, .5, 0),
                new Vector3d(0, 0, .5),
                false
        );
    }

    public Box transform(Matrix4dc m, boolean collapsed){
        return new Box(
                m.transformPosition(new Vector3d(center)),
                m.transformDirection(new Vector3d(x)),
                m.transformDirection(new Vector3d(y)),
                m.transformDirection(new Vector3d(z)),
                flat || collapsed
        );
    }
}
