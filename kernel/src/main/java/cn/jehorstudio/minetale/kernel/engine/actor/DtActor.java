package cn.jehorstudio.minetale.kernel.engine.actor;

import cn.jehorstudio.minetale.kernel.engine.act.translation.Vectors.Vec3;
import cn.jehorstudio.minetale.kernel.engine.actor.animation.AnimationPlayer;
import cn.jehorstudio.minetale.kernel.engine.actor.property.Material;
import cn.jehorstudio.minetale.kernel.lib.key.InputKey;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.AnimationLoader;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxModel;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxPose;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.GeometryLoader;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Group;
import org.joml.*;

import java.lang.Math;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public class DtActor extends Group {
    private final Vector3d position;
    private final Quaterniond rotation;
    private final Vector3d scale=new Vector3d(1.0);

    public Vector3dc position(){return position;}
    public Quaterniondc rotation(){return rotation;}
    public Vector3dc scale(){return scale;}

    private static final AtomicLong nextId=new AtomicLong();
    private final long instanceId=nextId.getAndIncrement();

    public long instanceId(){return instanceId;}

    private boolean interpolation=true;

    public boolean interpolation(){return interpolation;}
    public void setInterpolation(boolean enabled){
        interpolation=enabled;
    }

    private Model model;

    private BoxModel.State modelState;

    public Model model() {
        return model;
    }

    public BoxModel.State modelState() {
        return animation.snapshot() == null ? modelState : animation.snapshot();
    }

    public void setModel(Model model) {

        if (model == null) {
            clearAnimation();
            this.model = null;
            this.modelState = null;
            return;
        }

        if (!(model instanceof Model.Geckolib geometry)) {
            throw new IllegalArgumentException(
                    "DT Engine仅支持Bedrock Geometry模型"
            );
        }

        var asset = GeometryLoader.loadCached(geometry);

        clearAnimation();
        this.model = model;
        this.modelState = () -> asset;
    }

    protected final void setModelState(BoxModel.State state) {
        clearAnimation();
        this.model = null;
        this.modelState = state;
    }

    private final AnimationPlayer animation = new AnimationPlayer();

    public void playAnimation(String name) { playAnimation(name, 0); }

    public void playAnimation(String name, double start) {
        if (!(model instanceof Model.Geckolib geometry))
            throw new IllegalStateException("播放动画前需要设置模型");
        var clip = AnimationLoader.loadCached(geometry).get(name);
        if (clip == null) throw new IllegalArgumentException(geometry.getModelID() + " 找不到动画 " + name);
        animation.play(clip, start, modelState.model(), GeometryLoader.collisionCached(geometry));
    }

    public void pauseAnimation() { animation.pause(); }
    public void resumeAnimation() { animation.resume(); }
    public void clearAnimation() { animation.clear(); }
    public void setAnimationTime(double seconds) { animation.seek(seconds); }
    public void setAnimationSpeed(double speed) { animation.speed(speed); }
    public boolean isAnimationFinished() { return animation.finished(); }
    public double animationTime() { return animation.time(); }
    public BoxPose animatedCollisionPose() { return animation.collisionPose(); }

    private Material.Properties material=null;

    public DtActor(Vector3d initPosition, Quaterniond initRotation){
        this.position=new Vector3d(initPosition);
        this.rotation=new Quaterniond(initRotation).normalize();
    }

    @Override
    public void act(float delta){
        animation.advance(delta);
        onStep();
        flushEvents();

        super.act(delta);
    }

    public Vec3 getPosition(){return new Vec3(position);}

    public void setPosition(Vec3 value){
        position.set(value.x(), value.y(), value.z());
    }

    public void move(Vec3 offset){
        position.add(offset.x(), offset.y(), offset.z());
    }

    /** Blender 空间，前 +Y、上 +Z、右 +X。角度参数均为度。 */
    public void setRotation(double roll, double pitch, double yaw){
        rotation.identity();
        rotate(roll, pitch, yaw);
    }

    /** 按 Roll、Pitch、Yaw 顺序绕更新后的局部轴旋转。 */
    public void rotate(double roll, double pitch, double yaw){
        rotation.rotateY(Math.toRadians(roll))
                .rotateX(Math.toRadians(pitch))
                .rotateZ(Math.toRadians(yaw))
                .normalize();
    }

    public void roll(double angle){rotate(angle, 0.0, 0.0);}
    public void pitch(double angle){rotate(0.0, angle, 0.0);}
    public void yaw(double angle){rotate(0.0, 0.0, angle);}

    public Vec3 forwardDirection(){return new Vec3(rotation.transformUnitPositiveY(new Vector3d()));}
    public Vec3 upDirection(){return new Vec3(rotation.transformUnitPositiveZ(new Vector3d()));}
    public Vec3 rightDirection(){return new Vec3(rotation.transformUnitPositiveX(new Vector3d()));}

    public void lookAt(Vec3 target){
        Vec3 direction=target.sub(getPosition());
        if (direction.sameComponents(Vec3.ZERO)) return;

        Vector3d forward=direction.normalize().toVector();
        if (!forward.isFinite()) return;

        // 前向接近竖直时改用 +Y 作参考，保证右向可归一化。
        Vector3d reference=Math.abs(forward.z)>0.999999
                ? new Vector3d(0.0, 1.0, 0.0)
                : new Vector3d(0.0, 0.0, 1.0);
        Vector3d right=forward.cross(reference, new Vector3d()).normalize();
        Vector3d up=right.cross(forward, new Vector3d());
        var basis=new Matrix3d().setColumn(0, right)
                .setColumn(1, forward)
                .setColumn(2, up);
        rotation.setFromNormalized(basis).normalize();
    }

    public Vec3 getScale(){
        return new Vec3(scale);
    }

    public void setScale(Vec3 value){
        scale.set(value.x(), value.y(), value.z());
    }

    public void scaleBy(Vec3 factor){
        scale.mul(factor.x(), factor.y(), factor.z());
    }

    public void onStart(){
    }

    public Scene scene(){
        var parent=getParent();

        while (parent!=null){
            if (parent instanceof Scene scene){
                return scene;
            }

            parent=parent.getParent();
        }

        throw new IllegalStateException("Actor尚未加入Scene");
    }

    public void destroy(){remove();}

    public void onReceive(String message){
    }

    public void onKeyPressed(InputKey key){
    }

    public void onKeyReleased(InputKey key){
    }

    private final List<Action> pendingEvents=new ArrayList<>();

    protected final void scheduleEvent(Action event){
        pendingEvents.add(event);
    }

    private void flushEvents(){
        for (var event:pendingEvents){
            addAction(event);
        }

        pendingEvents.clear();
    }

    public void onStep(){
    }

    // ===材质===

    public void setMaterial(Material.Properties material) {this.material = material;}
    public Material.Properties material(){return material;}

    public void resetMaterial() {
        setMaterial(null);
    }

    /** 当尚未指定材质时，提供初始属性 */
    private Material.Properties materialOrDefault() {
        return material != null
                ? material
                : new Material.Properties(
                Material.BlendMode.OVERRIDE,
                new Vector3d(1.0),
                1.0,
                0.0,
                0.0,
                0.0
        );
    }

    public void setBlendMode(Material.BlendMode mode) {
        var m = materialOrDefault();

        setMaterial(new Material.Properties(
                mode,
                m.basecolor(),
                m.roughness(),
                m.metalness(),
                m.emission(),
                m.transparency()
        ));
    }

    public void setBasecolor(Vec3 color) {
        var m = materialOrDefault();

        setMaterial(new Material.Properties(
                m.blendMode(),
                color.toVector(),
                m.roughness(),
                m.metalness(),
                m.emission(),
                m.transparency()
        ));
    }

    public void setRoughness(double value) {
        var m = materialOrDefault();

        setMaterial(new Material.Properties(
                m.blendMode(),
                m.basecolor(),
                value,
                m.metalness(),
                m.emission(),
                m.transparency()
        ));
    }

    public void setMetalness(double value) {
        var m = materialOrDefault();

        setMaterial(new Material.Properties(
                m.blendMode(),
                m.basecolor(),
                m.roughness(),
                value,
                m.emission(),
                m.transparency()
        ));
    }

    public void setEmission(double value) {
        var m = materialOrDefault();

        setMaterial(new Material.Properties(
                m.blendMode(),
                m.basecolor(),
                m.roughness(),
                m.metalness(),
                value,
                m.transparency()
        ));
    }

    public void setTransparency(double value) {
        var m = materialOrDefault();

        setMaterial(new Material.Properties(
                m.blendMode(),
                m.basecolor(),
                m.roughness(),
                m.metalness(),
                m.emission(),
                value
        ));
    }
}
