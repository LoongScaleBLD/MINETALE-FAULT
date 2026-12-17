package cn.jehorstudio.minetale.kernel.actor.player.soul;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.lib.save.DataSlot;
import cn.jehorstudio.minetale.kernel.lib.save.SaveAccess;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.UUID;

/**
 * Soul运动物理
 * 为了保证平滑运动，其速度是受保护的，包外只读。
 * <p>但包内仍然可以强制 forceSetVelocity()；
 * <p>注意：除非初始状态继承速度，否则不应该用强制设置速度！
 * */
public class SoulPhysics {
    private final SaveAccess save = KernelRuntime.current().bindings().capability(SaveAccess.class);
    private final String keyPrefix;
    private final Vector3d savedPosition;
    private final Vector3d savedVelocity;
    private final Vector3d savedAcceleration;
    private final Quaterniond savedRotation;
    private final Vector3d savedAngularVelocity;
    private final Vector3d savedAngularAcceleration;

    SoulPhysics(UUID ownerID){
        keyPrefix = ownerID + ".soul_physics.";
        savedPosition = save.readVector3d(DataSlot.PLAYER, keyPrefix + "position", position);
        position.set(savedPosition);
        savedVelocity = save.readVector3d(DataSlot.PLAYER, keyPrefix + "velocity", velocity);
        velocity.set(savedVelocity);
        savedAcceleration = save.readVector3d(DataSlot.PLAYER, keyPrefix + "acceleration", acceleration);
        acceleration.set(savedAcceleration);
        savedRotation = save.readQuaterniond(DataSlot.PLAYER, keyPrefix + "rotation", rotation);
        rotation.set(savedRotation);
        savedAngularVelocity = save.readVector3d(DataSlot.PLAYER, keyPrefix + "angularVelocity", angularVelocity);
        angularVelocity.set(savedAngularVelocity);
        savedAngularAcceleration = save.readVector3d(DataSlot.PLAYER, keyPrefix + "angularAcceleration", angularAcceleration);
        angularAcceleration.set(savedAngularAcceleration);
    }

    private final Vector3d position = new Vector3d();
    public Vector3d position(){return position;}

    private final Vector3d velocity=new Vector3d();
    private final Vector3d acceleration=new Vector3d();

    public Vector3dc readVelocity() {return velocity;}
    public Vector3d acceleration() {return acceleration;}

    void forceSetVelocity(Vector3dc velocity){this.velocity.set(velocity);}

    public final Quaterniond rotation=new Quaterniond();
    private final Vector3d angularVelocity=new Vector3d();
    private final Vector3d angularAcceleration=new Vector3d();

    public Vector3dc getAngularVelocity() {return angularVelocity;}
    public Vector3d AngularAcceleration() {return angularAcceleration;}

    /**加速度阻尼*/
    private static final double ACCELERATION_DAMPING = 8.0;

    /**线速度阻尼*/
    private static final double VELOCITY_DAMPING = 2.0;

    /**角速度阻尼*/
    private static final double ANGULAR_VELOCITY_DAMPING = 2.0;

    // 为了简化运动系统，默认速度、加速度基于父坐标系，而旋转基于自身局部空间
    public void updateMotion(float deltaT){
        //使用指数阻尼

        //加速度衰减
        double accelerationDecay = Math.exp(-ACCELERATION_DAMPING * deltaT);

        //积分衰减种的加速度，得到速度变化所需的时间系数
        double accelerationTime = -Math.expm1(-ACCELERATION_DAMPING*deltaT)
                / ACCELERATION_DAMPING;

        double velocityDecay = Math.exp(-VELOCITY_DAMPING * deltaT);
        double angularDecay = Math.exp(-ANGULAR_VELOCITY_DAMPING * deltaT);

        //线速度与角速度更新
        velocity.fma(accelerationTime, acceleration).mul(velocityDecay);
        angularVelocity.fma(accelerationTime, angularAcceleration).mul(angularDecay);

        //位置与旋转更新
        position.fma(deltaT, velocity);
        rotation.integrate(deltaT, angularVelocity.x, angularVelocity.y,angularVelocity.z);

        //全局加速度阻尼
        acceleration.mul(accelerationDecay);
        angularAcceleration.mul(accelerationDecay);

        if (!position.equals(savedPosition)) {
            save.writeVector3d(DataSlot.PLAYER, keyPrefix + "position", position);
            savedPosition.set(position);
        }
        if (!velocity.equals(savedVelocity)) {
            save.writeVector3d(DataSlot.PLAYER, keyPrefix + "velocity", velocity);
            savedVelocity.set(velocity);
        }
        if (!acceleration.equals(savedAcceleration)) {
            save.writeVector3d(DataSlot.PLAYER, keyPrefix + "acceleration", acceleration);
            savedAcceleration.set(acceleration);
        }
        if (!rotation.equals(savedRotation)) {
            save.writeQuaterniond(DataSlot.PLAYER, keyPrefix + "rotation", rotation);
            savedRotation.set(rotation);
        }
        if (!angularVelocity.equals(savedAngularVelocity)) {
            save.writeVector3d(DataSlot.PLAYER, keyPrefix + "angularVelocity", angularVelocity);
            savedAngularVelocity.set(angularVelocity);
        }
        if (!angularAcceleration.equals(savedAngularAcceleration)) {
            save.writeVector3d(DataSlot.PLAYER, keyPrefix + "angularAcceleration", angularAcceleration);
            savedAngularAcceleration.set(angularAcceleration);
        }
    }
}
