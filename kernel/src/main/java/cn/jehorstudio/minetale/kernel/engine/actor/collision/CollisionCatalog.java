package cn.jehorstudio.minetale.kernel.engine.actor.collision;

import cn.jehorstudio.minetale.kernel.lib.resource.Model;

import javax.swing.*;
import java.util.*;

/**将碰撞盒模型组织成连续的 float 数组，供 CPU 碰撞查询读取*/
final class CollisionCatalog {

    // center, x, y, z，各占一个 vec4
    static final int STRIDE = 16;

    record Range(int first, int count) {}

    private final Map<Model, Range> ranges = new HashMap<>();

    private final float[] data;

    CollisionCatalog(CollisionCompile plan) {
        List<Box> boxes = new ArrayList<>(
                CollisionModels.get(null)
        );

        ranges.put(null, new Range(0, boxes.size()));

        for (var model : plan.models()) {
            var local = CollisionModels.get(model);

            ranges.put(
                    model,
                    new Range(boxes.size(), local.size())
            );

            boxes.addAll(local);
        }

        data = pack(boxes);
    }

    Range range(Model model) {
        return ranges.get(model);
    }

    // 内部使用，初始化后不再修改
    float[] data() {
        return data;
    }

    static float[] pack(List<Box> boxes) {
        float[] out = new float[
                Math.multiplyExact(boxes.size(), STRIDE)
                ];

        int i = 0;

        for (var b : boxes) {
            for (var v : List.of(b.center, b.x, b.y, b.z)) {
                out[i++] = (float) v.x;
                out[i++] = (float) v.y;
                out[i++] = (float) v.z;
                out[i++] = 0;
            }
        }

        return out;
    }
}