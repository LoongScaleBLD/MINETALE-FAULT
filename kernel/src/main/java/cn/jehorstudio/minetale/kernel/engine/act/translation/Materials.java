package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;
import cn.jehorstudio.minetale.kernel.engine.actor.property.Material;

import java.util.List;
import java.util.Map;

import static cn.jehorstudio.minetale.kernel.engine.act.DataType.*;

public final class Materials {

    public static final Map<String, BlockDefinition> CALLS =
            Map.of(
                    "resetMaterial", action("resetMaterial"),

                    "setBlendMode", BlockDefinition.instant(
                            List.of(STRING),
                            (args, blocks) ->
                                    "this.setBlendMode(%s.valueOf((%s).toUpperCase(java.util.Locale.ROOT)))"
                                            .formatted(
                                                    Material.BlendMode.class.getCanonicalName(),
                                                    args.getFirst()
                                            )
                    ),

                    "setBasecolor", action("setBasecolor", VEC3),
                    "setRoughness", action("setRoughness", DOUBLE),
                    "setMetalness", action("setMetalness", DOUBLE),
                    "setEmission", action("setEmission", DOUBLE),
                    "setTransparency", action("setTransparency", DOUBLE)
            );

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