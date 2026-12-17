package cn.jehorstudio.minetale;

import cn.jehorstudio.minetale.capabilities.access.CapabilityBridge;
import cn.jehorstudio.minetale.dimension.DimensionRegistry;
import cn.jehorstudio.minetale.dimension.DimensionAccessImplementation;
import cn.jehorstudio.minetale.dimension.UndergroundChunkGenerator;
import cn.jehorstudio.minetale.events.EventBridge;
import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.KernelStaticInitial;
import cn.jehorstudio.minetale.kernel.runtime.ImplementationBindings;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.lib.entity.ProxyEntityRegistry;
import cn.jehorstudio.minetale.lib.item.ItemRegistryImplementation;
import cn.jehorstudio.minetale.lib.block.BlockRegistryImplementation;
import cn.jehorstudio.minetale.sync.SyncNetwork;
import cn.jehorstudio.minetale.kernel.sync.SendToIntegrated;
import cn.jehorstudio.minetale.kernel.sync.server.RequestClient;
import cn.jehorstudio.minetale.kernel.sync.server.SendToClient;
import cn.jehorstudio.minetale.kernel.sync.CrossSideEvents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@Mod("minetale")
public class MineTale {
    public static final String modid="minetale";
    public static final SyncNetwork SYNC = new SyncNetwork();
    private final EventBridge eventBridge =new EventBridge();
    private final CapabilityBridge capabilityBridge = new CapabilityBridge();

    public MineTale(IEventBus modBus){
        KernelStaticInitial.initialize();

        BlockRegistryImplementation.register(modBus);
        ItemRegistryImplementation.register(modBus);
        ProxyEntityRegistry.register(modBus);
        DimensionRegistry.GENERATORS.register(modBus);
        UndergroundChunkGenerator.registerEvents(eventBridge::runtime);

        eventBridge.registerServer();
        registerKernelStartEvent();
        registerKernelStopEvent();

        modBus.addListener(DataGenImplementation::gatherData);
        modBus.addListener(SYNC::register);
        modBus.addListener(DimensionAccessImplementation::register);
        NeoForge.EVENT_BUS.addListener(DimensionRegistry::guardPlaceholder);
        NeoForge.EVENT_BUS.addListener(DimensionRegistry::enterUnderground);
    }

    private void registerKernelStartEvent(){
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event)->{
            var server = event.getServer();

            SYNC.openServer(server);
            var capabilities = capabilityBridge.registerServer(server);
            capabilities.put(RequestClient.class, SYNC.requestClient());
            capabilities.put(SendToClient.class, SYNC.sendToClient());

            capabilities.put(SendToIntegrated.class, SYNC);
            var side = server.isDedicatedServer() ? RuntimeSide.SERVER : RuntimeSide.INTEGRATED;
            var events = new java.util.HashSet<>(eventBridge.implementedEvents());
            events.addAll(CrossSideEvents.receivableOn(side));

            var serverRuntime=new KernelRuntime(
                    side,
                    new ImplementationBindings(
                            events,
                            capabilities
                    ),
                    20,
                    !event.getServer().isDedicatedServer(),
                    server
            );
            SYNC.bindServer(serverRuntime);
            eventBridge.bindRuntime(serverRuntime);

            serverRuntime.start();

        });
    }

    private void registerKernelStopEvent(){
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event)->{
            eventBridge.runtime().stop();
            eventBridge.unbindRuntime();
            SYNC.unbindServer();

        });
    }
}
