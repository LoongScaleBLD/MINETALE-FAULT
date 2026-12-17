package cn.jehorstudio.minetale.lib.entity;

import cn.jehorstudio.minetale.MineTale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class ProxyEntityRegistry {
    private ProxyEntityRegistry(){}

    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(
                    BuiltInRegistries.ENTITY_TYPE,
                    MineTale.modid
            );

    public static final Supplier<EntityType<MinecraftProxyEntity>> PROXY =
            TYPES.register(
                    "kernel_proxy",
                    ()-> EntityType.Builder
                            .of(MinecraftProxyEntity::new, MobCategory.MISC)
                            .sized(.5f,.5f)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .noSave()
                            .noSummon()
                            .build("minetale:kernel_proxy")
            );

    public static void register(IEventBus modBus){
        TYPES.register(modBus);
    }
}
