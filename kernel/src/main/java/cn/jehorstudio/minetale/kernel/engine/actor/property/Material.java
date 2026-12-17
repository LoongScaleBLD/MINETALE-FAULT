package cn.jehorstudio.minetale.kernel.engine.actor.property;

import org.joml.Vector3d;

public class Material {
    public record Properties(
            BlendMode blendMode,
            Vector3d basecolor,
            double roughness,
            double metalness,
            double emission,
            double transparency
    ){
    }

    /**材料属性和模型资源提供的属性的混合模式*/
    public enum BlendMode{
        OVERRIDE    //properties覆盖资源提供值
        ;
    }
}
