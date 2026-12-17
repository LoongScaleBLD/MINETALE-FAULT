package cn.jehorstudio.minetale;

import cn.jehorstudio.minetale.engine.NeoForgeDisplay;
import cn.jehorstudio.minetale.capabilities.access.CapabilityBridge;
import cn.jehorstudio.minetale.dimension.ProfileWorld;
import cn.jehorstudio.minetale.dimension.UndergroundSpecialEffects;
import cn.jehorstudio.minetale.events.EventBridge;
import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerJoinEvent;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerLeaveEvent;
import cn.jehorstudio.minetale.kernel.engine.render.capability.RenderDisplayAccess;
import cn.jehorstudio.minetale.kernel.engine.render.event.WindowSizeChanged;
import cn.jehorstudio.minetale.kernel.lib.key.InputStateAccess;
import cn.jehorstudio.minetale.kernel.runtime.ImplementationBindings;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.CrossSideEvents;
import cn.jehorstudio.minetale.kernel.sync.SendToIntegrated;
import cn.jehorstudio.minetale.kernel.sync.client.RequestServer;
import cn.jehorstudio.minetale.kernel.sync.client.SendToServer;
import cn.jehorstudio.minetale.lib.input.InputBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.UUID;


@Mod(value = MineTale.modid, dist = Dist.CLIENT)
public final class MineTaleClient {

    private KernelRuntime clientRuntime;
    private final EventBridge eventBridge = new EventBridge();
    private final CapabilityBridge capabilityBridge = new CapabilityBridge();
    private final InputBridge inputBridge = new InputBridge(()->clientRuntime);
    private UUID clientID;

    private int lastWidth = -1;
    private int lastHeight = -1;

    private final NeoForgeDisplay renderDisplay = new NeoForgeDisplay();

    public MineTaleClient(IEventBus modBus){
        NeoForge.EVENT_BUS.addListener(ProfileWorld::onPauseMenuInit);
        NeoForge.EVENT_BUS.addListener(ProfileWorld::tick);
        NeoForge.EVENT_BUS.addListener(ProfileWorld::shutDown);
        eventBridge.registerClient();
        inputBridge.registerClient(eventBridge.implementedEvents());

        eventBridge.implementedEvents().add(WindowSizeChanged.class);

        NeoForge.EVENT_BUS.addListener(this::onLogin);
        NeoForge.EVENT_BUS.addListener(this::onLogout);

        NeoForge.EVENT_BUS.addListener(renderDisplay::onRender);
        NeoForge.EVENT_BUS.addListener(this::checkWindowSize);

        modBus.addListener(inputBridge::registerMappings);

        modBus.addListener(this::registerDimensionEffects);
    }

    private void registerDimensionEffects(
            RegisterDimensionSpecialEffectsEvent event
    ){
        event.register(ResourceLocation.fromNamespaceAndPath(MineTale.modid, "underground"),new UndergroundSpecialEffects());
    }

    private void onLogin(ClientPlayerNetworkEvent.LoggingIn event){
        if (clientRuntime!=null) return;

        clientID=event.getPlayer().getUUID();
        var capabilities = capabilityBridge.registerClient();
        capabilities.put(RenderDisplayAccess.class, renderDisplay);
        capabilities.put(RequestServer.class, MineTale.SYNC.requestServer());
        capabilities.put(SendToIntegrated.class, (SendToIntegrated) MineTale.SYNC::sendFromClient);
        capabilities.put(SendToServer.class, MineTale.SYNC.sendToServer());
        eventBridge.implementedEvents().addAll(CrossSideEvents.receivableOn(RuntimeSide.CLIENT));
        capabilities.put(InputStateAccess.class, inputBridge);

        clientRuntime = new KernelRuntime(
                RuntimeSide.CLIENT,
                new ImplementationBindings(
                        eventBridge.implementedEvents(),
                        capabilities
                ),
                20,
                false,
                Minecraft.getInstance()
        );

        MineTale.SYNC.bindClient(clientRuntime);
        clientRuntime.start();
        eventBridge.bindRuntime(clientRuntime);
        clientRuntime.post(new PlayerJoinEvent(clientID));
    }

    private void onLogout(ClientPlayerNetworkEvent.LoggingOut event){
        if (clientRuntime==null) return;

        inputBridge.reset();
        clientRuntime.post(new PlayerLeaveEvent(clientID));

        MineTale.SYNC.unbindClient();
        eventBridge.unbindRuntime();

        clientRuntime.stop();
        clientRuntime=null;
    }


    private void checkWindowSize(RenderFrameEvent.Post event) {
        if (clientRuntime == null) return;

        var window = Minecraft.getInstance().getWindow();

        int width = window.getWidth();
        int height = window.getHeight();

        if (width == lastWidth && height == lastHeight) {
            return;
        }

        lastWidth = width;
        lastHeight = height;

        clientRuntime.post(
                new WindowSizeChanged(width, height)
        );
    }

}

