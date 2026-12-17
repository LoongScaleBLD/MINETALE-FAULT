package cn.jehorstudio.minetale.kernel.engine.action;

import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.actions.DelegateAction;

import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;

public final class LoopAction extends DelegateAction {
    private final IntPredicate condition;

    private int iteration;
    private boolean running;

    private LoopAction(IntPredicate condition, Action action){
        this.condition=condition;
        setAction(action);
    }

    public static Action actRepeat(int count, Action action){
        return new LoopAction(
                iteration-> iteration>=count,
                action
        );
    }

    public static Action actRepeatUntil(
            BooleanSupplier condition,
            Action action
    ){
        return new LoopAction(
                iteration-> condition.getAsBoolean(),
                action
        );
    }

    @Override
    protected boolean delegate(float delta){
        while (true){
            if (!running){
                if (condition.test(iteration)){
                    return true;
                }

                running=true;
            }
            if (!action.act(delta)){
                return false;
            }
            action.restart();
            iteration++;
            running=false;
        }
    }

    @Override
    public void restart(){
        super.restart();
        iteration=0;
        running=false;
    }
}
