package cn.jehorstudio.minetale.lib.model.obj;

import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

/** 用 Kernel 模型 ID 注册和查找独立 OBJ 模型，仅在客户端使用。 */
@EventBusSubscriber(modid = MineTale.modid, value = Dist.CLIENT)
public final class ObjModelAdapter {
    private ObjModelAdapter(){}

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event){
        for (Model.ObjModel model : Model.ObjModel.values()){
            event.register(modelLocation(ResourceLocation.parse(model.getModelID())));
        }
    }

    public static BakedModel getModel(Model.ObjModel model){
        return getModel(model.getModelID());
    }

    public static BakedModel getModel(String modelId){
        return getModel(ResourceLocation.parse(modelId));
    }

    /** 每次从当前 ModelManager 获取，资源重载后不会保留旧的烘焙结果；未知 ID 返回缺失模型。 */
    public static BakedModel getModel(ResourceLocation modelId){
        return Minecraft.getInstance().getModelManager().getModel(modelLocation(modelId));
    }

    private static ModelResourceLocation modelLocation(ResourceLocation id){
        return ModelResourceLocation.standalone(id);
    }
}
