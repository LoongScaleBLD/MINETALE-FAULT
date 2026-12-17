package cn.jehorstudio.minetale.kernel.engine.render.data;

import cn.jehorstudio.minetale.kernel.engine.act.translation.Vectors.Vec3;
import cn.jehorstudio.minetale.kernel.engine.actor.DtActor;
import cn.jehorstudio.minetale.kernel.engine.actor.Scene;
import cn.jehorstudio.minetale.kernel.engine.actor.light.Light;
import cn.jehorstudio.minetale.kernel.engine.actor.property.Material;
import cn.jehorstudio.minetale.kernel.engine.render.Projection;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxModel;

import com.badlogic.gdx.scenes.scene2d.Group;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class RenderSnapshot {

    public record Rotation(
            double x,
            double y,
            double z,
            double w
    ) {
        public Rotation(Quaterniondc value) {
            this(
                    value.x(),
                    value.y(),
                    value.z(),
                    value.w()
            );
        }

        public Quaterniond toQuaternion() {
            return new Quaterniond(x, y, z, w);
        }
    }

    public record ActorState(
            long id,
            Vec3 position,
            Rotation rotation,
            Vec3 scale,
            boolean interpolation,
            BoxModel.State geometry,
            Material.Properties material
    ) {
        public ActorState {
            material = copyMaterial(material);
        }

        public ActorState(DtActor actor) {
            this(
                    actor.instanceId(),
                    new Vec3(actor.position()),
                    new Rotation(actor.rotation()),
                    new Vec3(actor.scale()),
                    actor.interpolation(),
                    actor.modelState(),
                    actor.material()
            );
        }

        @Override
        public Material.Properties material() {
            return copyMaterial(material);
        }
    }

    public record CameraState(
            Vec3 position,
            Rotation rotation,
            double fov,
            Projection projection,
            boolean interpolation
    ) {}

    public record LightState(
            long id,
            Light.Type type,
            Vec3 position,
            Rotation rotation,
            Vec3 color,
            double intensity,
            double radius,
            double spread,
            boolean interpolation
    ) {
        public LightState(Light light) {
            this(
                    light.instanceId(),
                    light.type(),
                    new Vec3(light.position()),
                    new Rotation(light.rotation()),
                    new Vec3(light.color()),
                    light.intensity(),
                    light.radius(),
                    light.spread(),
                    light.interpolation()
            );
        }
    }

    private final long step;
    private final long timestamp;

    private final CameraState camera;
    private final Scene.Fog fog;

    public Scene.Fog fog() { return fog; }

    private final Map<Long, ActorState> actors;
    private final Map<Long, LightState> lights;

    private RenderSnapshot(
            long step, long timestamp,
            CameraState camera, Scene.Fog fog,
            Map<Long, ActorState> actors,
            Map<Long, LightState> lights
    ) {
        this.step = step;
        this.timestamp = timestamp;

        this.camera = camera;
        this.fog = fog;

        this.actors = actors;
        this.lights = lights;
    }

    public RenderSnapshot withCamera(CameraState view) {
        return new RenderSnapshot(step, timestamp, view, fog, actors, lights);
    }

    public long step() {
        return step;
    }

    public long timestamp() {
        return timestamp;
    }

    public CameraState camera() {
        return camera;
    }

    public Map<Long, ActorState> actors() {
        return actors;
    }

    public Map<Long, LightState> lights() {
        return lights;
    }

    public static RenderSnapshot capture(
            Scene scene,
            long step
    ) {
        Map<Long, ActorState> actors =
                new LinkedHashMap<>();

        Map<Long, LightState> lights =
                new LinkedHashMap<>();

        collect(scene, actors, lights);

        var c = scene.camera();

        var camera = new CameraState(
                new Vec3(c.position()),
                new Rotation(c.rotation()),
                c.fov(),
                c.projection(),
                c.interpolation()
        );

        return new RenderSnapshot(
                step, System.nanoTime(), camera, scene.fog(),
                Collections.unmodifiableMap(actors), Collections.unmodifiableMap(lights)
        );
    }

    private static void collect(
            Group group,
            Map<Long, ActorState> actors,
            Map<Long, LightState> lights
    ) {
        var children = group.getChildren();

        for (int i = 0; i < children.size; i++) {

            var child = children.get(i);

            if (child instanceof Light light) {
                lights.put(
                        light.instanceId(),
                        new LightState(light)
                );
            }

            if (child instanceof DtActor actor
                    && actor.modelState() != null) {

                actors.put(
                        actor.instanceId(),
                        new ActorState(actor)
                );
            }

            if (child instanceof Group nested) {
                collect(nested, actors, lights);
            }
        }
    }

    private static Material.Properties copyMaterial(
            Material.Properties material
    ) {
        if (material == null) return null;

        return new Material.Properties(
                material.blendMode(),
                new Vector3d(material.basecolor()),
                material.roughness(),
                material.metalness(),
                material.emission(),
                material.transparency()
        );
    }
}