package cn.jehorstudio.minetale.capabilities.access;

import cn.jehorstudio.minetale.engine.RenderContextImplementation;
import cn.jehorstudio.minetale.capabilities.access.entity.EntityDimensionAccessImplementation;
import cn.jehorstudio.minetale.dimension.BuildAccessImplementation;
import cn.jehorstudio.minetale.dimension.DimensionAccessImplementation;
import cn.jehorstudio.minetale.kernel.engine.render.capability.RenderContextAccess;
import cn.jehorstudio.minetale.kernel.dimension.DimensionAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.BuildAccess;
import cn.jehorstudio.minetale.kernel.lib.entity.EntityDimensionAccess;
import cn.jehorstudio.minetale.kernel.LogMineTale;
import cn.jehorstudio.minetale.kernel.lib.entity.ProxyEntity;
import cn.jehorstudio.minetale.kernel.lib.save.SaveAccess;
import cn.jehorstudio.minetale.lib.entity.ProxyEntityImplementation;
import cn.jehorstudio.minetale.lib.save.SaveAccessImplementation;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;

public final class CapabilityBridge {
    public Map<Class<?>, Object> registerServer(MinecraftServer server) {
        Map<Class<?>, Object> capabilities = new HashMap<>();

        new PlayerCapabilities().registerServer(capabilities, server);
        capabilities.put(EntityDimensionAccess.class, new EntityDimensionAccessImplementation(server));
        capabilities.put(DimensionAccess.class, new DimensionAccessImplementation(server));
        capabilities.put(BuildAccess.class, new BuildAccessImplementation());
        capabilities.put(ProxyEntity.class, new ProxyEntityImplementation(server));
        capabilities.put(SaveAccess.class, new SaveAccessImplementation(server));

        LogMineTale.LOGGER.info("服务端能力已全部注册完毕");
        return capabilities;
    }

    public Map<Class<?>, Object> registerClient() {
        Map<Class<?>, Object> capabilities = new HashMap<>();

        new PlayerCapabilities().registerClient(capabilities);
        capabilities.put(EntityDimensionAccess.class, new EntityDimensionAccessImplementation());

        capabilities.put(RenderContextAccess.class, new RenderContextImplementation());

        LogMineTale.LOGGER.info("客户端能力已全部注册完毕");
        return capabilities;
    }
}