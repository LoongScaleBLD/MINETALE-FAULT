package cn.jehorstudio.minetale.kernel.engine.action;

import com.badlogic.gdx.scenes.scene2d.Action;

import java.util.function.BooleanSupplier;

public class WaitAction extends Action {
    private final double seconds;

    private double remaining;
    private boolean started;

    public WaitAction(double seconds){
        this.seconds= Math.max(seconds, 0.0);
        this.remaining=this.seconds;
    }

    public static Action actWait(double seconds){
        return new WaitAction(seconds);
    }

    public static Action actWaitUntil(BooleanSupplier condition){
        return new Action() {
            @Override
            public boolean act(float delta) {
                return condition.getAsBoolean();
            }
        };
    }

    @Override
    public boolean act(float delta){
        if (!started){
            started=true;
            return false;
        }

        remaining-=delta;

        return remaining<=0.0;
    }

    @Override
    public void restart(){
        remaining=seconds;
        started=false;

    }
}
