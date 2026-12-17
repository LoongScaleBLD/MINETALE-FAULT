package cn.jehorstudio.minetale.kernel.engine.actor;

import cn.jehorstudio.minetale.kernel.engine.render.Projection;
import org.joml.Quaterniond;
import org.joml.Vector3d;

public final class Camera extends DtActor {

    private double fov;
    public double fov(){return fov;}

    public void setFov(double fov){
        this.fov=Math.clamp(fov,1.0,179.0);
    }

    private Projection projection;
    public Projection projection(){return projection;}

    public boolean isPerspective(){
        return projection==Projection.PERSPECTIVE;
    }

    public void setPerspective(boolean enabled){
        projection=enabled
                ? Projection.PERSPECTIVE
                : Projection.ORTHOGONALITY;
    }

    public void switchProjection(){
        setPerspective(!isPerspective());
    }

    public Camera(
            Vector3d position,
            Quaterniond rotation,
            double fov
    ){
        super(position,rotation);
        projection=Projection.PERSPECTIVE;
        setFov(fov);
    }

    public Camera(Vector3d position,Quaterniond rotation){
        this(position,rotation,45.0);
        projection=Projection.ORTHOGONALITY;
    }
}