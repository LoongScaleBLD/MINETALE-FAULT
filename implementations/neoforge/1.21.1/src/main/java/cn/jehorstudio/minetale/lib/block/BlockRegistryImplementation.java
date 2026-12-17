package cn.jehorstudio.minetale.lib.block;

import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.kernel.lib.Obtainability;
import cn.jehorstudio.minetale.kernel.lib.block.BlockRegistry;
import net.minecraft.commands.arguments.blocks.BlockInput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BlockRegistryImplementation {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MineTale.modid);

    private BlockRegistryImplementation() {}

    public static void register(IEventBus modBus) {
        for (var prototype : BlockRegistry.all()) {
            if (!prototype.common) continue;
            ResourceLocation id = ResourceLocation.parse(prototype.ID);
            var properties = BlockBehaviour.Properties.of();
            if (prototype.cutout) properties.noOcclusion();
            BLOCKS.registerSimpleBlock(id.getPath(), properties
                    .lightLevel(state -> prototype.lightLevel));
        }
        BLOCKS.register(modBus);
        NeoForge.EVENT_BUS.addListener(BlockRegistryImplementation::onCommand);
    }

    private static void onCommand(CommandEvent event) {
        for (var context = event.getParseResults().getContext(); context != null; context = context.getChild()) {
            for (var argument : context.getArguments().values()) {
                if (!(argument.getResult() instanceof BlockInput input)) continue;
                var id = BuiltInRegistries.BLOCK.getKey(input.getState().getBlock());
                var prototype = BlockRegistry.getByID(id.toString());
                if (prototype != null && prototype.common && prototype.obtainability == Obtainability.INTERNAL) {
                    event.setCanceled(true);
                    event.getParseResults().getContext().getSource()
                            .sendFailure(Component.translatable("commands.minetale.internal_block"));
                    return;
                }
            }
        }
    }
}
