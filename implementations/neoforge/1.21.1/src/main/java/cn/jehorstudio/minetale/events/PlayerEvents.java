package cn.jehorstudio.minetale.events;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.actor.player.Player;
import cn.jehorstudio.minetale.kernel.actor.player.events.OnItemTossEvent;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerJoinEvent;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerLeaveEvent;
import cn.jehorstudio.minetale.kernel.actor.player.events.TryUseEvent;
import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.lib.item.ItemAdapter;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;

import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class PlayerEvents {
    private final Consumer<Object> post;
    private final Supplier<KernelRuntime> runtimeSupplier;

    public PlayerEvents(
            Consumer<Object> post,
            Supplier<KernelRuntime> runtimeSupplier
    ){
        this.post=post;
        this.runtimeSupplier=runtimeSupplier;
    }

    public void registerServer(Set<Class<?>> implementedEvents){
            NeoForge.EVENT_BUS.addListener(this::onPlayerJoin);
            implementedEvents.add(PlayerJoinEvent.class);

            NeoForge.EVENT_BUS.addListener(this::onPlayerLeave);
            implementedEvents.add(PlayerLeaveEvent.class);

            NeoForge.EVENT_BUS.addListener(this::onUse);
            implementedEvents.add(TryUseEvent.class);
            NeoForge.EVENT_BUS.addListener(this::onItemToss);
            implementedEvents.add(OnItemTossEvent.class);
    }

    public void registerClient(Set<Class<?>> implementedEvents){
        // 客户端事件注册
        NeoForge.EVENT_BUS.addListener(this::onPlayerJoin);
        implementedEvents.add(PlayerJoinEvent.class);

        NeoForge.EVENT_BUS.addListener(this::onPlayerLeave);
        implementedEvents.add(PlayerLeaveEvent.class);
    }

    private void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event){
        post.accept(new PlayerJoinEvent(event.getEntity().getUUID()));
    }

    private void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event){
        post.accept(new PlayerLeaveEvent(event.getEntity().getUUID()));
    }

    private void onUse(RightClickItem event){
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var runtime = runtimeSupplier.get();
        if (runtime == null) return;
        var actor = runtime.playerMap().getFromUUID(player.getUUID());
        if (actor != null) post.accept(new TryUseEvent(
                actor, ItemAdapter.toKernel(event.getItemStack())));
    }

    private void onItemToss(ItemTossEvent event){
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;

        KernelRuntime runtime=runtimeSupplier.get();
        if (runtime==null) return;

        Player kernelPlayer = runtime.playerMap().getFromUUID(player.getUUID());
        if (kernelPlayer==null) return;

        ItemInstance item= ItemAdapter.toKernel(
                event.getEntity().getItem()
        );

        OnItemTossEvent kernelEvent = new OnItemTossEvent(
                kernelPlayer,
                item,
                new OnItemTossEvent.SpawnControl()
        );

        post.accept(kernelEvent);

        if (kernelEvent.spawnControl().isSuppressed()){event.setCanceled(true);}
    }
}
