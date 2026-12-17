package cn.jehorstudio.minetale.kernel.lib;

import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**在Kernel里，默认将局部坐标+Z方向作为前方*/
public class CoordinateSpace {
    //父坐标系
    private CoordinateSpace parent;

    public CoordinateSpace(CoordinateSpace parent){
        this.parent=parent;
    }

    public CoordinateSpace getParent(){return parent;}

    private final Vector3d location=new Vector3d();
    public Vector3d location(){return location;}

    //相对于父坐标系的轴朝向，描述坐标系基轴朝向的四元数
    private final Quaterniond orientation = new Quaterniond();
    public Quaterniond orientation(){return orientation;}

    public Vector3d toParent(Vector3d position) {//当前空间转换为父坐标空间
        return orientation.transform(position).add(location);
    }

    public Vector3d fromParent(Vector3d position) {//父坐标空间转换为当前坐标空间
        return orientation.transformInverse(position.sub(location));
    }


    public Vector3d convertTo(Vector3d position, CoordinateSpace target) {//将当前空间的坐标原地转换到目标空间
        if (getRoot() != target.getRoot()) {
            throw new IllegalArgumentException("坐标系不连通");
        }

        return target.toRoot().invert().mul(toRoot()).transformPosition(position);
    }

    public CoordinateSpace getRoot(){
        CoordinateSpace current = this;

        while (current.parent != null){
            current = current.parent;
        }

        return current;
    }

    public Matrix4d toRoot(){
        if (parent==null){
            return new Matrix4d();
        }

        return parent.toRoot().mul(new Matrix4d().translation(location).rotate(orientation));
    }
}
