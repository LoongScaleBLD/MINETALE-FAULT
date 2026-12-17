package cn.jehorstudio.minetale.lib.item;

import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.kernel.lib.item.ItemPrototype;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public class ItemAdapter {
    private ItemAdapter(){}

    public static ItemInstance toKernel(ItemStack stack){
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        ItemPrototype prototype = ItemRegistry.getByID(id.toString());

        if (prototype==null){
            prototype=new ItemPrototype(
                    id.getNamespace(),
                    id.getPath()
            );
        }

        return new ItemInstance(prototype, stack.getCount());
    }

}
