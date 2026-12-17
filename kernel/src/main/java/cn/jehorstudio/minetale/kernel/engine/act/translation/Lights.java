package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;
import cn.jehorstudio.minetale.kernel.engine.actor.light.Light;

import java.util.List;
import java.util.Map;

import static cn.jehorstudio.minetale.kernel.engine.act.DataType.*;

public final class Lights {

    public static final Map<String, BlockDefinition> LIGHT_CALLS =
            Map.of(
                    "setType", BlockDefinition.instant(
                            List.of(STRING),
                            (args, blocks) ->
                                    "this.setType(%s.valueOf((%s).toUpperCase(java.util.Locale.ROOT)))"
                                            .formatted(
                                                    Light.Type.class.getCanonicalName(),
                                                    args.getFirst()
                                            )
                    ),

                    "setIntensity", action("setIntensity", DOUBLE),

                    "setColor", BlockDefinition.instant(
                            List.of(VEC3),
                            (args, blocks) ->
                                    "this.setColor((%s).toVector())"
                                            .formatted(args.getFirst())
                    ),

                    "setSpread", action("setSpread", DOUBLE),
                    "setRadius", action("setRadius", DOUBLE)
            );

    public static final Map<String, BlockDefinition> FOG_CALLS = Map.of(
            "setFogDensity", fogAction("setFogDensity", DOUBLE),
            "setFogColor", fogAction("setFogColor", VEC3),
            "setAnisotropy", fogAction("setAnisotropy", DOUBLE)
    );

    private static BlockDefinition fogAction(String name, DataType type) {
        return BlockDefinition.instant(List.of(type),
                (args, blocks) -> "scene()." + name + "(" + args.getFirst() + ")");
    }

    private static BlockDefinition action(
            String name,
            DataType... parameters
    ) {
        return BlockDefinition.instant(
                List.of(parameters),
                (args, blocks) ->
                        "this." + name + "("
                                + String.join(", ", args)
                                + ")"
        );
    }
}