package cn.jehorstudio.minetale.capabilities.access.entity;

import cn.jehorstudio.minetale.MineTale;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import cn.jehorstudio.minetale.kernel.lib.entity.EntityDimensionAccess;
import cn.jehorstudio.minetale.kernel.lib.Dimension;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

public final class EntityDimensionAccessImplementation implements EntityDimensionAccess {
    private final MinecraftServer server;

    public EntityDimensionAccessImplementation(){
        this(null);
    }

    public EntityDimensionAccessImplementation(MinecraftServer server){
        this.server = server;
    }

    @Override
    public Dimension get(UUID entityID){
        Level level = server == null ? ClientAccess.findLevel(entityID) : findLevel(server, entityID);
        if (level == null){
            throw new IllegalArgumentException("没有找到实体: " + entityID);
        }
        var dimension = level.dimension();
        if (dimension.equals(Level.OVERWORLD)) return Dimension.OVERWORLD;
        if (dimension.equals(Level.NETHER)) return Dimension.NETHER;
        if (dimension.equals(Level.END)) return Dimension.END;
        if (dimension.equals(ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.fromNamespaceAndPath(MineTale.modid, "underground")))){
            return Dimension.UNDERGROUND;
        }
        return Dimension.OTHER;
    }

    public static ServerLevel findLevel(MinecraftServer server, UUID entityID){
        for (ServerLevel level : server.getAllLevels()){
            Entity entity = level.getEntity(entityID);
            if (entity != null && !entity.isRemoved()) return level;
        }
        return null;
    }

    private static final class ClientAccess {
        private static Level findLevel(UUID entityID){
            var level = Minecraft.getInstance().level;
            if (level != null){
                for (Entity entity : level.entitiesForRendering()){
                    if (entity.getUUID().equals(entityID) && !entity.isRemoved()) return level;
                }
            }
            return null;
        }
    }
}
