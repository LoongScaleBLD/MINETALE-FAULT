package cn.jehorstudio.minetale.kernel.event;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.contract.EventContractIndex;
import cn.jehorstudio.minetale.kernel.runtime.ImplementationBindings;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeState;
import org.greenrobot.eventbus.EventBus;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class EventSystem {
    private final KernelRuntime runtime;
    private final ImplementationBindings bindings;
    private final EventBus eventBus = EventBus.builder()
            .eventInheritance(false)
            .throwSubscriberException(true)
            .strictMethodVerification(true)
            .logNoSubscriberMessages(false)
            .sendNoSubscriberEvent(false)
            .build();
    private final List<Object> subscribers = new ArrayList<>();
    private int postingDepth;

    public EventSystem(KernelRuntime runtime, ImplementationBindings bindings) {
        this.runtime = Objects.requireNonNull(runtime);
        this.bindings = Objects.requireNonNull(bindings);
        GeneratedSubscribers.registerAll(this);
    }

    public void registerSubscriber(Object subscriber) {
        if (runtime.getState()==RuntimeState.ENDING){
            throw new IllegalStateException("已经结束的运行时不能再注册事件订阅");
        }

        eventBus.register(Objects.requireNonNull(subscriber));
        subscribers.add(subscriber);
    }

    public void unregisterSubscriber(Object subscriber){
        Objects.requireNonNull(subscriber);
        if (subscribers.remove(subscriber)){
            eventBus.unregister(subscriber);
        }
    }

    public void post(Object event) {
        Objects.requireNonNull(event);
        if (runtime.getState() != RuntimeState.RUNNING) return;
        var requirements = EventContractIndex.EVENTS.get(event.getClass());
        if (requirements == null || !runtime.getSide().accepts(requirements.keySet())) {
            throw new IllegalArgumentException("当前端没有此事件：" + runtime.getSide() + " " + event.getClass().getName());
        }
        if (!bindings.events().contains(event.getClass())) {
            throw new IllegalStateException("事件未声明实现：" + event.getClass().getName());
        }
        postingDepth++;
        try {
            runtime.inContext(()-> eventBus.post(event));
        } catch (RuntimeException | Error failure) {
            runtime.stop();
            throw failure;
        } finally {
            postingDepth--;
            if (runtime.getState() == RuntimeState.ENDING) {
                stop();
            }
        }
    }

    public void stop() {
        if (runtime.getState() != RuntimeState.ENDING) {
            throw new IllegalStateException("不能在此阶段释放订阅：" + runtime.getState());
        }
        if (postingDepth == 0) {
            subscribers.forEach(eventBus::unregister);
            subscribers.clear();
        }
    }
}
