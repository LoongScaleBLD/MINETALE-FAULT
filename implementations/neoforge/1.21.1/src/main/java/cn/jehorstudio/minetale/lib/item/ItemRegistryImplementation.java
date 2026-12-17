package cn.jehorstudio.minetale.lib.item;

import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.kernel.lib.block.BlockRegistry;
import net.minecraft.world.item.BlockItem;
import cn.jehorstudio.minetale.kernel.lib.Obtainability;
import cn.jehorstudio.minetale.kernel.lib.item.ItemPrototype;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;

public class ItemRegistryImplementation {
    private ItemRegistryImplementation(){}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MineTale.modid);

    public static void register(IEventBus modBus){
        for (ItemPrototype prototype: ItemRegistry.all()){
            var block = BlockRegistry.getByID(prototype.ID);
            if (prototype.asBlock && (block == null || !block.common)) continue;
            ResourceLocation id = ResourceLocation.parse(prototype.ID);

            Item.Properties properties = new Item.Properties().stacksTo(prototype.maxCount);

            if (prototype.asBlock) {
                ITEMS.register(id.getPath(), () -> new BlockItem(BuiltInRegistries.BLOCK.get(id), properties));
            } else {
                ITEMS.registerSimpleItem(id.getPath(), properties);
            }
        }

        ITEMS.register(modBus);
        MineTaleCreativeTabs.register(modBus);
        NeoForge.EVENT_BUS.addListener(ItemRegistryImplementation::onCommand);
    }

    private static void onCommand(CommandEvent event) {
        for (var context = event.getParseResults().getContext(); context != null; context = context.getChild()) {
            for (var argument : context.getArguments().values()) {
                if (!(argument.getResult() instanceof ItemInput input)) continue;
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(input.getItem());
                ItemPrototype prototype = ItemRegistry.getByID(id.toString());
                if (prototype != null && prototype.obtainability == Obtainability.INTERNAL) {
                    event.setCanceled(true);
                    event.getParseResults().getContext().getSource()
                            .sendFailure(Component.translatable(
                                    "commands.minetale.internal_item"
                            ));
                    return;
                }
            }
        }
    }
}
