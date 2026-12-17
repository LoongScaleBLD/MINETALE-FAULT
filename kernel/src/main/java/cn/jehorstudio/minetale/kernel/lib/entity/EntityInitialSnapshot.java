package cn.jehorstudio.minetale.kernel.lib.entity;

import cn.jehorstudio.minetale.kernel.lib.entity.render.EntityStateSnapshot;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * 仅渲染初始化时使用一次，后续使用更轻量级的 EntityStateSnapshot 更新状态
 * <p>animatable: 指的是是否带动画，和Geckolib格式模型绑定
 * */
public record EntityInitialSnapshot(
        EntityStateSnapshot startState,
        Model.ObjModel objModel,
        Model.Geckolib geckoModel,
        boolean animatable,
        boolean glowing,
        Vector3fc colorOverride
) {
    public EntityInitialSnapshot(
            EntityStateSnapshot startState,
            Model.ObjModel objModel,
            boolean glowing
            ){
        this(startState,objModel,null,false,glowing);
    }

    public EntityInitialSnapshot(
            EntityStateSnapshot startState,
            Model.Geckolib geckoModel,
            boolean animatable,
            boolean glowing,
            Vector3fc colorOverride
    ){
        this(startState,null,geckoModel,animatable,glowing,colorOverride);
    }

    public EntityInitialSnapshot(
            EntityStateSnapshot startState,
            Model.ObjModel objModel,
            Model.Geckolib geckoModel,
            boolean animatable,
            boolean glowing){
        this(startState,objModel,geckoModel,animatable,glowing,null);
    }

    public EntityInitialSnapshot(EntityStateSnapshot startState, Model.ObjModel objModel,
                                 boolean glowing, Vector3fc colorOverride) {
        this(startState, objModel,null,false,glowing,colorOverride);
    }

    public EntityInitialSnapshot {
        if (objModel !=null && geckoModel!=null){
            throw new IllegalArgumentException("不能同时指定两种格式的模型外观");
        }
        colorOverride = colorOverride == null ? null : new Vector3f(colorOverride);
    }
}
