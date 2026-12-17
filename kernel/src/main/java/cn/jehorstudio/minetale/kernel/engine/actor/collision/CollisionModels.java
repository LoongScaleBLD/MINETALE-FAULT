package cn.jehorstudio.minetale.kernel.engine.actor.collision;

import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxPose;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.GeometryLoader;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class CollisionModels {

    private static final List<Box> UNIT =
            List.of(Box.unit());

    private static final Map<Model, List<Box>> CACHE =
            new ConcurrentHashMap<>();

    public static List<Box> get(Model model) {
        return model == null
                ? UNIT
                : CACHE.computeIfAbsent(
                model,
                CollisionModels::load
        );
    }

    private static List<Box> load(Model model) {

        if (!(model instanceof Model.Geckolib geometry)) {
            return UNIT;
        }

        var asset = GeometryLoader.collisionCached(geometry);
        return asset == null ? UNIT : boxes(new BoxPose(asset));
    }

    static List<Box> boxes(BoxPose pose) {
        var asset = pose.model();

        var transform = new Matrix4d();

        List<Box> result = new ArrayList<>();

        for (int i = 0; i < asset.boxes().size(); i++) {

            var box = asset.boxes().get(i);
            var halfSize = box.halfSize();

            // 碰撞只处理具有体积的Box
            if (halfSize.x() == 0
                    || halfSize.y() == 0
                    || halfSize.z() == 0) {
                continue;
            }

            pose.boxTransform(i, transform);

            var center = transform.transformPosition(
                    new Vector3d()
            );

            var x = transform.transformDirection(
                    new Vector3d(halfSize.x(), 0, 0)
            );

            var y = transform.transformDirection(
                    new Vector3d(0, halfSize.y(), 0)
            );

            var z = transform.transformDirection(
                    new Vector3d(0, 0, halfSize.z())
            );

            if (transform.determinant3x3() == 0) continue;
            result.add(new Box(
                    center,
                    x, y, z,
                    false
            ));
        }

        return List.copyOf(result);
    }
}
