package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;

import java.util.List;
import java.util.Map;

import static cn.jehorstudio.minetale.kernel.engine.act.DataType.*;

public final class Transform {

    public static final Map<String, BlockDefinition> CALLS=Map.ofEntries(
            // 位置
            Map.entry("getPosition", read("getPosition")),
            Map.entry("setPosition", action("setPosition", VEC3)),
            Map.entry("move", action("move", VEC3)),

            // 旋转
            Map.entry("setRotation", action("setRotation", DOUBLE, DOUBLE, DOUBLE)),
            Map.entry("rotate", action("rotate", DOUBLE, DOUBLE, DOUBLE)),
            Map.entry("roll", action("roll", DOUBLE)),
            Map.entry("pitch", action("pitch", DOUBLE)),
            Map.entry("yaw", action("yaw", DOUBLE)),
            Map.entry("lookAt", action("lookAt", VEC3)),
            Map.entry("getForward", read("forwardDirection")),
            Map.entry("getUp", read("upDirection")),
            Map.entry("getRight", read("rightDirection")),

            // 缩放
            Map.entry("getScale", read("getScale")),
            Map.entry("setScale", action("setScale", VEC3)),
            Map.entry("scaleBy", action("scaleBy", VEC3)),

            // 插值
            Map.entry("setInterpolation", action("setInterpolation", BOOLEAN))
    );

    private static BlockDefinition read(String name){
        return new BlockDefinition(
                List.of(), VEC3,
                (args, blocks) -> "this."+name+"()"
        );
    }

    private static BlockDefinition action(
            String name, DataType... parameters
    ){
        return BlockDefinition.instant(
                List.of(parameters),
                (args, blocks) ->
                        "this."+name+"("+String.join(", ", args)+")"
        );
    }
}