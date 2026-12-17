package cn.jehorstudio.minetale.kernel.engine.actor.collision;

import cn.jehorstudio.minetale.kernel.engine.actor.DtActor;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;

import java.util.*;

/**一次碰撞查询时所需的数据*/
final class CollisionBatch {
    // 三个vec4：位置、四元数、缩放
    final float[] transforms;

    // uvec4：变换索引、局部盒索引、Actor 索引、保留
    final int[] refs;

    final float[] local;

    final int left, right, rightOffset;

    final boolean sameGroup;

    private CollisionBatch(
            float[] transforms,
            int[] refs,
            float[] local,
            int left,
            int right,
            boolean sameGroup
    ) {
        this.transforms = transforms;
        this.refs = refs;
        this.local = local;
        this.left = left;
        this.right = right;
        this.sameGroup = sameGroup;
        this.rightOffset = sameGroup ? 0 : left;
    }

    long pairs() {
        return sameGroup
                ? (long) left * (left - 1) / 2
                : (long) left * right;
    }

    int boxCount() {
        return refs.length / 4;
    }

    static CollisionBatch capture(
            CollisionCatalog catalog,
            List<DtActor> left,
            List<DtActor> right,
            boolean same
    ) {
        var unique = new IdentityHashMap<DtActor, Integer>();
        List<DtActor> actors = new ArrayList<>();

        for (var group : List.of(left, right)) {
            for (var a : group) {
                if (!unique.containsKey(a)) {
                    unique.put(a, actors.size());
                    actors.add(a);
                }
            }
        }

        float[] transforms = new float[
                Math.multiplyExact(actors.size(), 12)
                ];

        double ox = 0, oy = 0, oz = 0;

        // 先在 double 空间中转换为相对坐标，再转 float
        if (!actors.isEmpty()) {
            var p = actors.getFirst().position();

            ox = p.x();
            oy = p.y();
            oz = p.z();
        }

        var ranges = new CollisionCatalog.Range[actors.size()];

        float[] local = catalog.data();
        var additional = new ArrayList<Box>();

        // 处理编译期没有收集到的模型
        var extra = new HashMap<Model, CollisionCatalog.Range>();

        for (int i = 0; i < actors.size(); i++) {
            var a = actors.get(i);
            var p = a.position();
            var q = a.rotation();
            var s = a.scale();

            int k = i * 12;

            transforms[k]     = (float) (p.x() - ox);
            transforms[k + 1] = (float) (p.y() - oy);
            transforms[k + 2] = (float) (p.z() - oz);

            transforms[k + 4] = (float) q.x();
            transforms[k + 5] = (float) q.y();
            transforms[k + 6] = (float) q.z();
            transforms[k + 7] = (float) q.w();

            transforms[k + 8]  = (float) s.x();
            transforms[k + 9]  = (float) s.y();
            transforms[k + 10] = (float) s.z();

            var animated = a.animatedCollisionPose();
            var range = animated == null ? catalog.range(a.model()) : null;
            if (range == null && animated == null) range = extra.get(a.model());
            if (range == null) {
                var boxes = animated == null ? CollisionModels.get(a.model()) : CollisionModels.boxes(animated);
                range = new CollisionCatalog.Range(local.length / 16 + additional.size(), boxes.size());
                additional.addAll(boxes);
                if (animated == null) extra.put(a.model(), range);
            }
            ranges[i] = range;
        }

        // 动画姿态按实例打包，一次扩容，保留静态目录的索引
        if (!additional.isEmpty()) {
            var append = CollisionCatalog.pack(additional);
            int old = local.length;
            local = Arrays.copyOf(local, Math.addExact(old, append.length));
            System.arraycopy(append, 0, local, old, append.length);
        }

        int na = count(left, unique, ranges);
        int nb = same ? na : count(right, unique, ranges);

        int[] refs = new int[
                Math.multiplyExact(
                        Math.addExact(na, same ? 0 : nb),
                        4
                )
                ];

        fill(left, unique, ranges, refs, 0);

        if (!same) {
            fill(right, unique, ranges, refs, na * 4);
        }

        return new CollisionBatch(
                transforms,
                refs,
                local,
                na,
                nb,
                same
        );
    }

    private static int count(
            List<DtActor> group,
            IdentityHashMap<DtActor, Integer> ids,
            CollisionCatalog.Range[] ranges
    ) {
        int n = 0;

        for (var a : group) {
            n = Math.addExact(n, ranges[ids.get(a)].count());
        }

        return n;
    }

    private static void fill(
            List<DtActor> group,
            IdentityHashMap<DtActor, Integer> ids,
            CollisionCatalog.Range[] ranges,
            int[] out,
            int k
    ) {
        for (var a : group) {
            int id = ids.get(a);

            var r = ranges[id];

            for (int j = 0; j < r.count(); j++) {
                out[k++] = id;
                out[k++] = r.first() + j;
                out[k++] = id;
                out[k++] = 0;
            }
        }
    }
}
