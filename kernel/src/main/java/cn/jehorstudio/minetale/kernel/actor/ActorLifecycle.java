package cn.jehorstudio.minetale.kernel.actor;

import cn.jehorstudio.minetale.kernel.event.EventSystem;
import cn.jehorstudio.minetale.kernel.timeline.Timeline;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import org.greenrobot.eventbus.Subscribe;

import java.util.*;

public final class ActorLifecycle {
    private final Timeline root;
    private final EventSystem events;

    private final Set<Actor> registered =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private boolean active;

    public ActorLifecycle(Timeline root, EventSystem events){
        this.root=root;
        this.events=events;
    }

    //判断是否包含@Subscribe方法
    private static final ClassValue<Boolean> SUBSCRIBER =
            new ClassValue<>() {
                @Override
                protected Boolean computeValue(Class<?> type) {
                    return Arrays.stream(type.getMethods())
                            .anyMatch(m->
                                    m.isAnnotationPresent(Subscribe.class));
                }
            };

    public void start(){
        if (active) return;
        active= true;
        refresh();
    }

    public void stop(){
        if (!active) return;
        active=false;

        for (Actor actor: registered){
            events.unregisterSubscriber(actor);
        }
        registered.clear();
    }

    //对象树变化时重新计算订阅关系
    public void refresh(){
        if (!active) return;

        Set<Actor> current =
                Collections.newSetFromMap(new IdentityHashMap<>());

        collect(root,current);

        //注销已经不在对象树的Actor
        for (Actor actor: List.copyOf(registered)){
            if (!current.contains(actor)){
                events.unregisterSubscriber(actor);
                registered.remove(actor);
            }
        }

        for (Actor actor:current){
            if (SUBSCRIBER.get(actor.getClass())
                    && !registered.contains(actor)){
                events.registerSubscriber(actor);
                registered.add(actor);
            }
        }
    }

    private static void collect(Group group, Set<Actor> result){
        for (Actor child:group.getChildren()){
            result.add(child);

            if (child instanceof Group nested){
                collect(nested, result);
            }
        }
    }
}
