package cn.jehorstudio.minetale.kernel.engine.actor.light;

import cn.jehorstudio.minetale.kernel.engine.actor.DtActor;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public class Light extends DtActor {
    private double intensity=0d;
    public double intensity(){return intensity;}
    public void setIntensity(double intensity){this.intensity=Math.max(0,intensity);}

    private final Vector3d color=new Vector3d(1d);
    public Vector3d color(){return color;}
    public void setColor(Vector3dc color){
        this.color.set(
                Math.max(color.x(), 0d),
                Math.max(color.y(), 0d),
                Math.max(color.z(), 0d)
        );
    }

    public Light(Vector3d initPosition, Quaterniond initRotation){
        super(initPosition,initRotation);
    }

    public Light(Vector3d initPosition){
        super(initPosition,new Quaterniond());
    }

    public Light(Vector3d initPosition,Quaterniond initRotation, double intensity, Vector3dc color){
        super(initPosition,initRotation);
        this.intensity=intensity;
        setColor(color);
    }

    public Light(Vector3d initPosition, double intensity, Vector3dc color){
        super(initPosition,new Quaterniond());
        this.intensity=intensity;
        setColor(color);
    }

    public enum Type {
        SPOT, AREA
    }
    private Type type = Type.SPOT;
    public Type type() {
        return type;
    }
    public void setType(Type type) {
        this.type = type;
    }
    // 正方形面光沿局部 +Y 发光。扩散使用全角，单位为度
    private double spread = 180d;

    public double spread() { return spread; }

    /** 0° 为平行光束，180° 向整个正半球发光 */
    public void setSpread(double degrees) {
        if (!Double.isFinite(degrees)) throw new IllegalArgumentException("扩散角须为有限数");
        spread = Math.clamp(degrees, 0d, 180d);
    }

    private double radius = 0d;
    public double radius() {
        return radius;
    }
    /** 面光为边长 */
    public void setRadius(double radius) {
        this.radius = radius;
    }
}
