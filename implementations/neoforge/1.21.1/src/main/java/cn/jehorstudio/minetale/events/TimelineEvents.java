package cn.jehorstudio.minetale.events;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.timeline.events.StepEvent;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Set;
import java.util.function.Supplier;

public class TimelineEvents {
    private final Supplier<KernelRuntime> runtimeSupplier;

    public TimelineEvents(Supplier<KernelRuntime> runtimeSupplier){this.runtimeSupplier=runtimeSupplier;}

    public void registerServer(Set<Class<?>> implementedEvents){
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> onTick());
        implementedEvents.add(StepEvent.class);
    }

    public void registerClient(Set<Class<?>> implementedEvents){
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            if (!Minecraft.getInstance().isPaused()) {
                onTick();
            }
        });
        implementedEvents.add(StepEvent.class);
    }

    private void onTick(){
        KernelRuntime runtime = runtimeSupplier.get();
        if (runtime!=null){
            runtime.advanceStep();
        }
    }
}
