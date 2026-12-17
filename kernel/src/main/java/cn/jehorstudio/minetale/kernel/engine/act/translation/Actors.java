package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;

import java.util.List;
import java.util.Map;

public final class Actors {

    public static final BlockDefinition SPAWN=BlockDefinition.instant(
            List.of(DataType.STRING),
            (args, blocks) ->
                    "scene().spawn(%s)".formatted(args.getFirst())
    );

    public static final BlockDefinition DESTROY=BlockDefinition.instant(
            List.of(),
            (args, blocks) -> "destroy()"
    );

    public static final BlockDefinition SET_MODEL =
            BlockDefinition.instant(
                    List.of(DataType.STRING),
                    (args, blocks) ->
                            "setModel("
                                    + Model.Geckolib.class.getCanonicalName()
                                    + ".valueOf("
                                    + args.getFirst()
                                    + "))"
            ).withCompileHook(
                    (plan, owner, args) ->
                            plan.model(owner, args.getFirst())
            );

    public static final Map<String, BlockDefinition> CALLS=Map.of(
            "spawn", SPAWN,
            "destroy", DESTROY,
            "setModel", SET_MODEL
    );
}
