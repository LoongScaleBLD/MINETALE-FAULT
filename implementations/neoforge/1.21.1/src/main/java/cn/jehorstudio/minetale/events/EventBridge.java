package cn.jehorstudio.minetale.events;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.LogMineTale;
import cn.jehorstudio.minetale.kernel.runtime.ImplementationBindings;

import java.util.HashSet;
import java.util.Set;

public class EventBridge {
    private final ThreadLocal<KernelRuntime> runtime = new ThreadLocal<>();
    public KernelRuntime runtime() { return runtime.get(); }

    private final Set<Class<?>> implementedEvents = new HashSet<>();
    public Set<Class<?>> implementedEvents(){return implementedEvents;}

    public ImplementationBindings bindings(){return new ImplementationBindings(implementedEvents);}

    public void bindRuntime(KernelRuntime runtime){this.runtime.set(runtime);}
    public void unbindRuntime(){this.runtime.remove();}

    public void registerServer(){
        new TimelineEvents(this::runtime).registerServer(implementedEvents);
        new PlayerEvents(this::post,this::runtime).registerServer(implementedEvents);

        LogMineTale.LOGGER.info("服务端事件已全部注册完毕");
    }

    public void registerClient(){
        new TimelineEvents(this::runtime).registerClient(implementedEvents);
        new PlayerEvents(this::post,this::runtime).registerClient(implementedEvents);

        LogMineTale.LOGGER.info("客户端事件已全部注册完毕");
    }

    private void post(Object event){
        if (runtime() != null){
            runtime().post(event);
        }
    }
}
