package cn.jehorstudio.minetale.lib.item;

import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.kernel.lib.block.BlockRegistry;
import cn.jehorstudio.minetale.kernel.lib.Obtainability;
import cn.jehorstudio.minetale.kernel.lib.item.ItemPrototype;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class MineTaleCreativeTabs {
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(
                    Registries.CREATIVE_MODE_TAB,
                    MineTale.modid
            );

    public static final Supplier<CreativeModeTab> MINETALE =
            TABS.register("main",()-> CreativeModeTab.builder().title(Component.translatable("itemGroup.minetale.main"))
                    .icon(()-> new ItemStack(
                            item(ItemRegistry.SOUL)))
                    .displayItems((parameters, output)->{
                        for (ItemPrototype prototype: ItemRegistry.all()){
                            var block = BlockRegistry.getByID(prototype.ID);
                            if (prototype.asBlock && (block == null || !block.common)) continue;
                            if (prototype.obtainability == Obtainability.NORMAL) {
                                output.accept(item(prototype));
                            }
                        }
                    })
                    .build()
            );

    private MineTaleCreativeTabs(){}

    private static Item item(ItemPrototype prototype){
        return BuiltInRegistries.ITEM.get(
                ResourceLocation.parse(prototype.ID)
        );
    }

    public static void register(IEventBus modBus){
        TABS.register(modBus);
    }
}
