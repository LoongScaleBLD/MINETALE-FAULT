package cn.jehorstudio.minetale.kernel.timeline;

import cn.jehorstudio.minetale.kernel.actor.KernelGroup;
import cn.jehorstudio.minetale.kernel.actor.ActorLifecycle;
import cn.jehorstudio.minetale.kernel.event.EventSystem;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.timeline.events.StepEvent;

public class Timeline extends KernelGroup {
    private final ActorLifecycle lifecycle;

    public Timeline(int stepsPerSecond, RuntimeSide side, EventSystem events){
        fixedDeltaTime=1d/stepsPerSecond;

        renderClock = side==RuntimeSide.CLIENT
                ? new RenderClock()
                : null;

        lifecycle = events==null
            ? null
            : new ActorLifecycle(this,events);
    }

    public void startActorTree(){
        if (lifecycle!=null) lifecycle.start();
    }

    public void stopActorTree(){
        if (lifecycle!=null) lifecycle.stop();
    }

    public void actorTreeChanged(){
        if (lifecycle!=null) lifecycle.refresh();
    }

    private final double fixedDeltaTime;
    public double getFixedDeltaTime() {return fixedDeltaTime;}

    private long timeBeforeUpdated = System.nanoTime();
    private double realDeltaTime;
    public double getRealDeltaTime() {return realDeltaTime;}

    private long step;
    public long getStep(){return step;}

    public StepEvent advanceStep(){
        step++;
        long now=System.nanoTime();
        realDeltaTime=(now-timeBeforeUpdated)/1_000_000_000.0;
        timeBeforeUpdated=now;

        act((float) fixedDeltaTime);

        return new StepEvent(step, fixedDeltaTime, realDeltaTime);
    }

    private final RenderClock renderClock;

    public RenderClock renderClock(){return renderClock;}
}
