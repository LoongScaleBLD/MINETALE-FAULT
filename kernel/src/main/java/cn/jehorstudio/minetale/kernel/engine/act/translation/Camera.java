package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;

import java.util.List;
import java.util.Map;

import static cn.jehorstudio.minetale.kernel.engine.act.DataType.*;

public final class Camera {

    public static final Map<String, BlockDefinition> CALLS=Map.ofEntries(
            // 位置
            Map.entry("getCameraPosition", read("getPosition", VEC3)),
            Map.entry("setCameraPosition", action("setPosition", VEC3)),
            Map.entry("moveCamera", action("move", VEC3)),

            // 旋转
            Map.entry("setCameraRotation", action("setRotation", DOUBLE, DOUBLE, DOUBLE)),
            Map.entry("rotateCamera", action("rotate", DOUBLE, DOUBLE, DOUBLE)),
            Map.entry("cameraRoll", action("roll", DOUBLE)),
            Map.entry("cameraPitch", action("pitch", DOUBLE)),
            Map.entry("cameraYaw", action("yaw", DOUBLE)),
            Map.entry("cameraLookAt", action("lookAt", VEC3)),

            Map.entry("getCameraForward", read("forwardDirection", VEC3)),
            Map.entry("getCameraUp", read("upDirection", VEC3)),
            Map.entry("getCameraRight", read("rightDirection", VEC3)),

            // FOV
            Map.entry("getFov", read("fov", DOUBLE)),
            Map.entry("setFov", action("setFov", DOUBLE)),

            // 投影
            Map.entry("isPerspective", read("isPerspective", BOOLEAN)),
            Map.entry("setPerspective", action("setPerspective", BOOLEAN)),
            Map.entry("switchProjection", action("switchProjection")),

            // 插值
            Map.entry("setCameraInterpolation", action("setInterpolation", BOOLEAN))
    );

    private static BlockDefinition read(
            String name, DataType type
    ){
        return new BlockDefinition(
                List.of(), type,
                (args, blocks) -> "camera()."+name+"()"
        );
    }

    private static BlockDefinition action(
            String name, DataType... parameters
    ){
        return BlockDefinition.instant(
                List.of(parameters),
                (args, blocks) ->
                        "camera()."+name+"("+String.join(", ", args)+")"
        );
    }
}