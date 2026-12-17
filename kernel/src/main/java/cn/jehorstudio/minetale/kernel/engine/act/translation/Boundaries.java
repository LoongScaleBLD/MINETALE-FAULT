package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Boundaries {
    public static final Map<String, Map<Integer, BlockDefinition>>
            CALLS = createCalls();

    private static Map<String, Map<Integer, BlockDefinition>>
    createCalls() {

        Map<String, Map<Integer, BlockDefinition>> calls =
                new HashMap<>();

        // 单方向尺寸设置和扩张
        for (String direction : List.of(
                "Top", "Bottom",
                "Left", "Right",
                "Forward", "Back"
        )) {
            register(calls, "set" + direction + "Distance", 1);
            register(calls, "expand" + direction, 1);
        }

        // 双方向尺寸设置和扩张
        for (String axis : List.of(
                "TopBottom",
                "LeftRight",
                "ForwardBack"
        )) {
            register(calls, "set" + axis, 1, 2);
            register(calls, "expand" + axis, 1, 2);
        }

        // 整体设置和扩张
        register(calls, "setAll", 1, 3, 6, 7);
        register(calls, "expandAll", 1, 3, 6);

        // 厚度
        register(calls, "setThickness", 1);
        register(calls, "expandThickness", 1);

        // 尺寸读取
        for (String property : List.of(
                "topDistance", "bottomDistance",
                "leftDistance", "rightDistance",
                "forwardDistance", "backDistance",
                "thickness",
                "width", "height", "depth"
        )) {
            String name = "get"
                    + Character.toUpperCase(property.charAt(0))
                    + property.substring(1);

            calls.put(
                    name,
                    Map.of(0, read(property))
            );
        }

        return Map.copyOf(calls);
    }

    private static void register(
            Map<String, Map<Integer, BlockDefinition>> calls,
            String name,
            int... arities
    ) {
        Map<Integer, BlockDefinition> overloads =
                new HashMap<>();

        for (int arity : arities) {
            overloads.put(
                    arity,
                    action(name, arity)
            );
        }

        calls.put(name, Map.copyOf(overloads));
    }

    private static BlockDefinition action(
            String name,
            int arity
    ) {
        return BlockDefinition.instant(
                Collections.nCopies(arity, DataType.DOUBLE),

                (args, blocks) ->
                        "this." + name + "("
                                + String.join(", ", args)
                                + ")"
        );
    }

    private static BlockDefinition read(String name) {
        return new BlockDefinition(
                List.of(),
                DataType.DOUBLE,

                (args, blocks) ->
                        "this." + name + "()"
        );
    }
}
