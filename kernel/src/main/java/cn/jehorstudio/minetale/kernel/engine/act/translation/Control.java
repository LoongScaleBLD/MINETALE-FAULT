package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;

import java.util.List;
import java.util.Map;

public final class Control {

    public static final BlockDefinition IF=new BlockDefinition(
            List.of(DataType.BOOLEAN),
            null,
            (args, blocks) -> "(%s) ? %s : %s".formatted(
                    args.getFirst(),
                    blocks.getFirst(),
                    blocks.size()>1
                            ? blocks.get(1)
                            : "actSequence()"
            )
    );

    public static final BlockDefinition REPEAT_UNTIL=new BlockDefinition(
            List.of(DataType.BOOLEAN),
            null,
            (args, blocks) ->
                    "actRepeatUntil(() -> %s, %s)".formatted(
                            args.getFirst(),
                            blocks.getFirst()
                    )
    );

    public static final BlockDefinition WAIT_UNTIL=new BlockDefinition(
            List.of(DataType.BOOLEAN),
            null,
            (args, blocks) ->
                    "actWaitUntil(() -> %s)".formatted(
                            args.getFirst()
                    )
    );

    public static final BlockDefinition WAIT=new BlockDefinition(
            List.of(DataType.DOUBLE),
            null,
            (args, blocks) ->
                    "actWait(%s)".formatted(args.getFirst())
    );

    public static final BlockDefinition REPEAT=new BlockDefinition(
            List.of(DataType.INT),
            null,
            (args, blocks) ->
                    "actRepeat(Math.max(0, %s), %s)".formatted(
                            args.getFirst(),
                            blocks.getFirst()
                    )
    );

    public static final Map<String, BlockDefinition> CALLS=Map.of(
            "wait", WAIT,
            "waitUntil", WAIT_UNTIL
    );
}