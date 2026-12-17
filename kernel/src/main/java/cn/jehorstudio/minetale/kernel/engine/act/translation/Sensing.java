package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.capability.Access;
import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;
import cn.jehorstudio.minetale.kernel.engine.actor.collision.CollisionCompile;
import cn.jehorstudio.minetale.kernel.lib.key.InputKey;
import cn.jehorstudio.minetale.kernel.lib.key.InputStateAccess;

import java.util.List;
import java.util.Map;

public final class Sensing {
    public static final Map<String, InputKey> KEYS=Map.of(
            "move_up", InputKey.UP,
            "move_down", InputKey.DOWN,
            "move_forward", InputKey.FORWARD,
            "move_back", InputKey.BACK,
            "move_left", InputKey.LEFT,
            "move_right", InputKey.RIGHT
    );

    public static String keyCode(String literal){
        if (!literal.startsWith("\"") || !literal.endsWith("\"")){
            throw new IllegalStateException("键名必须是字符串字面量");
        }
        String name=literal.substring(1,literal.length()-1);
        InputKey key=KEYS.get(name);

        if (key==null){
            throw new IllegalArgumentException("未知键名: "+name);
        }

        return InputKey.class.getName()+"."+key.name();
    }

    private static final BlockDefinition COLLISION_SELF =
            new BlockDefinition(
                    List.of(DataType.STRING),
                    DataType.BOOLEAN,
                    (args, blocks) -> {
                        CollisionCompile.literal(args.getFirst());

                        return "scene().collisions().hit(this, %s)"
                                .formatted(args.getFirst());
                    }
            ).withCompileHook(
                    (plan, owner, args) -> plan.query(owner, args)
            );

    private static final BlockDefinition COLLISION_PAIR =
            new BlockDefinition(
                    List.of(DataType.STRING, DataType.STRING),
                    DataType.BOOLEAN,
                    (args, blocks) -> {
                        CollisionCompile.literal(args.getFirst());
                        CollisionCompile.literal(args.getLast());

                        return "scene().collisions().hit(%s, %s)"
                                .formatted(
                                        args.getFirst(),
                                        args.getLast()
                                );
                    }
            ).withCompileHook(
                    (plan, owner, args) -> plan.query(owner, args)
            );

    public static final Map<String, Map<Integer, BlockDefinition>>
            ACTOR_OVERLOADS = Map.of(
            "isColliding", Map.of(
                    1, COLLISION_SELF
            )
    );

    public static final Map<String, BlockDefinition> CALLS = Map.of(
            "isColliding", COLLISION_PAIR,

            "isKeyPressed", new BlockDefinition(
                    List.of(DataType.STRING),
                    DataType.BOOLEAN,
                    (args, block) -> "%s.get(%s.class).isPressed(%s)"
                            .formatted(
                                    Access.class.getName(),
                                    InputStateAccess.class.getName(),
                                    keyCode(args.getFirst())
                            )
            )
    );
}
