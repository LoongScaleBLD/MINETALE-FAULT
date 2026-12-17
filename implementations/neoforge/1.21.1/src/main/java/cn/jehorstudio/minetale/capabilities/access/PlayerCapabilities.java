package cn.jehorstudio.minetale.capabilities.access;

import cn.jehorstudio.minetale.capabilities.access.player.PlayerModelOffsetAccessImplementation;
import cn.jehorstudio.minetale.capabilities.access.player.PlayerInventoryAccessImplementation;
import cn.jehorstudio.minetale.capabilities.access.player.PlayerPhysicsStateAccessImplementation;
import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerPhysicsStateAccess;
import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerModelOffsetAccess;
import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerInventoryAccess;
import net.minecraft.server.MinecraftServer;

import java.util.Map;

public class PlayerCapabilities {
    public void registerServer(Map<Class<?>, Object> capabilities, MinecraftServer server){
        capabilities.put(
                PlayerInventoryAccess.class,
                new PlayerInventoryAccessImplementation(server)
        );

        capabilities.put(
                PlayerPhysicsStateAccess.class,
                new PlayerPhysicsStateAccessImplementation(server)
        );

        capabilities.put(
                PlayerModelOffsetAccess.class,
                new PlayerModelOffsetAccessImplementation()
        );
    }

    public void registerClient(Map<Class<?>, Object> capabilities){
        capabilities.put(
                PlayerInventoryAccess.class,
                new PlayerInventoryAccessImplementation()
        );

        capabilities.put(
                PlayerModelOffsetAccess.class,
                new PlayerModelOffsetAccessImplementation()
        );
    }
}
