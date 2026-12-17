package cn.jehorstudio.minetale.lib.entity;

import cn.jehorstudio.minetale.capabilities.access.entity.EntityDimensionAccessImplementation;
import cn.jehorstudio.minetale.kernel.lib.entity.ProxyEntity;
import cn.jehorstudio.minetale.kernel.lib.entity.EntityInitialSnapshot;
import cn.jehorstudio.minetale.kernel.lib.entity.render.EntityStateSnapshot;
import cn.jehorstudio.minetale.kernel.lib.entity.ProxyEntityInitial;
import cn.jehorstudio.minetale.lib.save.SaveAccessImplementation;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ProxyEntityImplementation implements ProxyEntity {
    private final MinecraftServer server;
    private final ProxyEntityInitial persistence;

    private final Map<UUID, MinecraftProxyEntity> entities = new HashMap<>();

    public ProxyEntityImplementation(MinecraftServer server){
        this.server=server;
        persistence = new ProxyEntityInitial(new SaveAccessImplementation(server));
        NeoForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        if (event.getServer() != server) return;
        NeoForge.EVENT_BUS.unregister(this);
        persistence.restore((id, dimension, snapshot) -> {
            var location = ResourceLocation.tryParse(dimension);
            if (location == null) return false;
            var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, location));
            return level != null && spawn(id, snapshot, level);
        });
    }

    @Override
    public boolean createProxyEntity(
            UUID entityID,
            UUID creatorID,
            EntityInitialSnapshot init
    ){
        var level = EntityDimensionAccessImplementation.findLevel(server, creatorID);
        if (level == null || !spawn(entityID, init, level)) return false;
        persistence.created(entityID, creatorID, level.dimension().location().toString(), init);
        return true;
    }

    private boolean spawn(UUID entityID, EntityInitialSnapshot init, ServerLevel level) {
        MinecraftProxyEntity existing = entities.get(entityID);
        if (existing != null && !existing.isRemoved()) return false;
        MinecraftProxyEntity entity = ProxyEntityRegistry.PROXY.get().create(level);

        if (entity==null){return false;}

        entity.initialize(init);

        if (!level.addFreshEntity(entity)){return false;}

        entities.put(entityID, entity);
        return true;
    }

    @Override
    public boolean removeProxyEntity(UUID entityID) {
        MinecraftProxyEntity entity = entities.remove(entityID);

        boolean stored = persistence.remove(entityID);
        if (entity == null || entity.isRemoved()) {
            return stored;
        }

        entity.discard();
        return true;
    }

    @Override
    public void setTransform(
            UUID entityID,
            EntityStateSnapshot snapshot
    ) {
        MinecraftProxyEntity entity = entities.get(entityID);

        if (entity == null || entity.isRemoved()) {
            return;
        }

        entity.applyState(snapshot);
        persistence.transform(entityID, snapshot);
    }
}
