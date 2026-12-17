package cn.jehorstudio.minetale.kernel.engine.actor;

import cn.jehorstudio.minetale.kernel.engine.act.translation.Vectors.Vec3;
import cn.jehorstudio.minetale.kernel.engine.actor.collision.CollisionRouter;
import cn.jehorstudio.minetale.kernel.engine.play.CompiledPlay;
import cn.jehorstudio.minetale.kernel.engine.play.TextureAtlas;
import cn.jehorstudio.minetale.kernel.lib.key.InputKey;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

public class Scene extends Group {
    // 颜色是线性 RGB 单次散射反照率
    public record Fog(double density, Vec3 color, double anisotropy) {}
    private Fog fog = new Fog(0.0, new Vec3(1, 1, 1), 0.0);

    public Fog fog() { return fog; }

    public void setFogDensity(double density) {
        if (Double.isFinite(density))
            fog = new Fog(Math.clamp(density, 0.0, Float.MAX_VALUE), fog.color(), fog.anisotropy());
    }

    public void setFogColor(Vec3 color) {
        if (Double.isFinite(color.x()) && Double.isFinite(color.y()) && Double.isFinite(color.z()))
            fog = new Fog(fog.density(), new Vec3(Math.clamp(color.x(), 0, 1),
                    Math.clamp(color.y(), 0, 1), Math.clamp(color.z(), 0, 1)), fog.anisotropy());
    }

    public void setAnisotropy(double anisotropy) {
        if (Double.isFinite(anisotropy))
            fog = new Fog(fog.density(), fog.color(), Math.clamp(anisotropy, -0.98, 0.98));
    }

    private final Camera camera;
    public Camera camera(){return camera;};

    public Scene(Vector3d initPosition, Quaterniond initRotation, double initFov){
        camera=new Camera(initPosition,initRotation,initFov);
    }
    public Scene(Vector3d initPosition, Quaterniond initRotation){
        camera=new Camera(initPosition,initRotation);
    }

    public void onStart(){

    }

    private final CollisionRouter collisions =
            new CollisionRouter(this);

    public CollisionRouter collisions() {
        return collisions;
    }

    @Override
    public void act(float delta){
        onStep();
        flushEvents();

        super.act(delta);
    }

    private CompiledPlay play;

    public void bindPlay(CompiledPlay play) {
        if (this.play != null) {
            throw new IllegalStateException("Scene已经绑定Play");
        }
        collisions.configure(
                play.collisionPlan(),
                play.actors()
        );
        this.play = play;
    }

    public Scene scene(){
        return this;
    }

    public DtActor spawn(String id){
        return spawn(id, new Vector3d(), new Quaterniond());
    }

    public DtActor spawn(
            String id,
            Vector3d position,
            Quaterniond rotation
    ){
        var actor = play.createActor(id, position, rotation);

        addActor(actor);
        actor.onStart();

        return actor;
    }

    public void broadcast(String message){
        dispatch(this,
                scene -> scene.onReceive(message),
                actor -> actor.onReceive(message)
        );
    }

    public void keyPressed(InputKey key){
        dispatch(this,
                scene -> scene.onKeyPressed(key),
                actor -> actor.onKeyPressed(key)
        );
    }

    public void keyReleased(InputKey key){
        dispatch(this,
                scene -> scene.onKeyReleased(key),
                actor -> actor.onKeyReleased(key)
        );
    }

    private void dispatch(
            Actor actor,
            Consumer<Scene> sceneEvent,
            Consumer<DtActor> actorEvent
    ){
        if (actor instanceof DtActor dtActor){
            actorEvent.accept(dtActor);
        }else if (actor instanceof Scene scene){
            sceneEvent.accept(scene);
        }

        if (actor instanceof Group group){
            var children=group.getChildren();
            var snapshot=children.begin();

            try {
                for (int i=0,n=children.size;i<n;i++){
                    dispatch(snapshot[i],sceneEvent,actorEvent);
                }
            }finally {
                children.end();
            }
        }
    }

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

    public TextureAtlas atlas() {

        if (play != null) {
            return play.atlas();
        }

        return TextureAtlas.compile(
                EnumSet.allOf(Model.Geckolib.class)
        );
    }
}
