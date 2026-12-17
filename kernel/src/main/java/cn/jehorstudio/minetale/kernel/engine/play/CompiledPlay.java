package cn.jehorstudio.minetale.kernel.engine.play;

import cn.jehorstudio.minetale.kernel.engine.act.compile.Compiler;
import cn.jehorstudio.minetale.kernel.engine.actor.DtActor;
import cn.jehorstudio.minetale.kernel.engine.actor.Scene;
import cn.jehorstudio.minetale.kernel.engine.actor.collision.CollisionCompile;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.Map;

public record CompiledPlay(
        Class<? extends Scene> scene,
        Map<String, Class<? extends DtActor>> actors,
        CollisionCompile collisionPlan,
        TextureAtlas atlas
) {

    /** 编译Play内含的全部ACT */
    public static CompiledPlay compile(Play play) {
        return Compiler.compile(play);
    }

    public Scene createScene(
            Vector3d position,
            Quaterniond rotation
    ){
        try {
            var instance = scene.getConstructor(
                    Vector3d.class,
                    Quaterniond.class
            ).newInstance(position, rotation);

            instance.bindPlay(this);

            return instance;
        } catch (ReflectiveOperationException error){
            throw new IllegalStateException(
                    "无法创建Scene", error
            );
        }
    }

    public DtActor createActor(
            String id,
            Vector3d position,
            Quaterniond rotation
    ){
        var type = actors.get(id);

        if (type==null){
            throw new IllegalArgumentException(
                    "未知的Actor类型: "+id
            );
        }

        try {
            return type.getConstructor(
                    Vector3d.class,
                    Quaterniond.class
            ).newInstance(position, rotation);
        } catch (ReflectiveOperationException error){
            throw new IllegalStateException(
                    "无法创建Actor: "+id, error
            );
        }
    }
}
