package cn.jehorstudio.minetale.kernel.engine.action;

import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;

import java.util.function.Supplier;

/**推迟Action的创建，等到它需要执行的时候*/
public final class DeferredAction extends Action {
    private final Supplier<Action> factory;

    private Action action;

    public DeferredAction(Supplier<Action> factory){
        this.factory=factory;
    }

    public static Action defer(Supplier<Action> factory){
        return new DeferredAction(factory);
    }

    @Override
    public boolean act(float delta){
        if (action==null){
            action=factory.get();
            action.setTarget(getTarget());
            action.setActor(getActor());
        }
        return action.act(delta);
    }

    @Override
    public void restart(){
        release();
    }

    @Override
    public void setActor(Actor actor){
        if (actor==null){
            release();
        } else if (action!=null){
            action.setActor(actor);
        }
        super.setActor(actor);
    }

    @Override
    public void setTarget(Actor target){
        super.setTarget(target);

        if (action!=null){
            action.setTarget(target);
        }
    }

    private void release(){
        if (action!=null){
            var previous = action;
            action=null;
            previous.setActor(null);
        }
    }
}
