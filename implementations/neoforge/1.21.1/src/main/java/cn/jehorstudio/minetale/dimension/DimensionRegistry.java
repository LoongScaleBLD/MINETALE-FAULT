package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.MineTale;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;

public class DimensionRegistry {
    public static final ResourceKey<Level> UNDERGROUND =
            ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.fromNamespaceAndPath(MineTale.modid, "underground"));
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>>
        GENERATORS = DeferredRegister.create(
            BuiltInRegistries.CHUNK_GENERATOR,
            MineTale.modid
    );

    public static void guardPlaceholder(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var underground = player.server.getLevel(DimensionRegistry.UNDERGROUND);
        if (underground == null || underground.getChunkSource().getGenerator() instanceof UndergroundChunkGenerator) return;
        if (event.getDimension() == DimensionRegistry.UNDERGROUND || player.level().dimension() == DimensionRegistry.UNDERGROUND) {
            var parked = ParkedPlayer.get(player.connection.getConnection());
            if (parked == null || !parked.moving()) event.setCanceled(true);
        }
    }

    public static void enterUnderground(PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var server = player.server;
        if (!server.isSingleplayerOwner(player.getGameProfile())) return;
        var level = server.getLevel(UNDERGROUND);
        if (level == null || !(level.getChunkSource().getGenerator() instanceof UndergroundChunkGenerator generator)
                || generator.sendJoin == null) return;

        player.yBodyRot = player.yBodyRotO = generator.bodyYaw;
        generator.sendJoin.run();
    }

    static {
        GENERATORS.register(
                "underground",
                ()-> UndergroundChunkGenerator.CODEC
        );
    }
}
