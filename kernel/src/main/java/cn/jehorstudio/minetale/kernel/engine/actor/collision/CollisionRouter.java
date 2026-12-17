package cn.jehorstudio.minetale.kernel.engine.actor.collision;

import cn.jehorstudio.minetale.kernel.engine.actor.DtActor;
import cn.jehorstudio.minetale.kernel.engine.actor.Scene;
import com.badlogic.gdx.scenes.scene2d.Group;

import java.util.*;

/**场景与角色的 CPU 碰撞查询入口*/
public final class CollisionRouter {
    private final Scene scene;

    private Map<Class<? extends DtActor>, String> types =
            Map.of();

    private CollisionCatalog catalog =
            new CollisionCatalog(CollisionCompile.empty());

    public CollisionRouter(Scene scene) {
        this.scene = scene;
    }


    public void configure(
            CollisionCompile plan,
            Map<String, Class<? extends DtActor>> actors
    ) {
        Map<Class<? extends DtActor>, String> map = new HashMap<>();

        var participating = plan.participatingTypes();

        actors.forEach((id, type) -> {
            if (participating.contains(id)) {
                map.put(type, id);
            }
        });

        types = Map.copyOf(map);
        catalog = new CollisionCatalog(plan);
    }

    public boolean hit(DtActor self, String target) {
        List<DtActor> right = new ArrayList<>();

        collect(scene, target, right);

        return run(List.of(self), right, false);
    }

    public boolean hit(String source, String target) {
        List<DtActor> left = new ArrayList<>();

        collect(scene, source, left);

        boolean same = source.equals(target);

        List<DtActor> right = same
                ? left
                : new ArrayList<>();

        if (!same) {
            collect(scene, target, right);
        }

        return run(left, right, same);
    }

    private void collect(
            Group group,
            String id,
            List<DtActor> out
    ) {
        var children = group.getChildren();

        for (int i = 0; i < children.size; i++) {
            var child = children.get(i);

            if (child instanceof DtActor a
                    && id.equals(types.get(a.getClass()))) {
                out.add(a);
            }

            if (child instanceof Group nested) {
                collect(nested, id, out);
            }
        }
    }

    private boolean run(
            List<DtActor> left,
            List<DtActor> right,
            boolean same
    ) {
        if (left.isEmpty()
                || right.isEmpty()
                || (same && left.size() < 2)) {
            return false;
        }

        var batch = CollisionBatch.capture(
                catalog,
                left,
                right,
                same
        );

        if (batch.pairs() == 0) return false;

        return CollisionMath.cpu(batch);
    }
}
