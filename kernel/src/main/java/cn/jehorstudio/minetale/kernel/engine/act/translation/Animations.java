package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;

import java.util.List;
import java.util.Map;

public final class Animations {
    private Animations() {}

    private static BlockDefinition command(String name, DataType... types) {
        return BlockDefinition.instant(List.of(types),
                (args, blocks) -> name + "(" + String.join(", ", args) + ")");
    }

    public static final Map<String, BlockDefinition> CALLS = Map.of(
            "playAnimation", command("playAnimation", DataType.STRING),
            "pauseAnimation", command("pauseAnimation"),
            "resumeAnimation", command("resumeAnimation"),
            "clearAnimation", command("clearAnimation"),
            "setAnimationTime", command("setAnimationTime", DataType.DOUBLE),
            "setAnimationSpeed", command("setAnimationSpeed", DataType.DOUBLE),
            "animationTime", new BlockDefinition(List.of(), DataType.DOUBLE, (a, b) -> "animationTime()"),
            "isAnimationFinished", new BlockDefinition(List.of(), DataType.BOOLEAN, (a, b) -> "isAnimationFinished()")
    );

    public static final Map<String, Map<Integer, BlockDefinition>> OVERLOADS = Map.of(
            "playAnimation", Map.of(2, command("playAnimation", DataType.STRING, DataType.DOUBLE))
    );
}
