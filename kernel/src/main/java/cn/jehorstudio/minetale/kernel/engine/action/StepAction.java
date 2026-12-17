package cn.jehorstudio.minetale.kernel.engine.action;

import com.badlogic.gdx.scenes.scene2d.Action;

public final class StepAction extends Action {

    private final Runnable body;

    public StepAction(Runnable body){
        this.body=body;
    }

    public static StepAction stepEvent(Runnable body){
        return new StepAction(body);
    }

    @Override
    public boolean act(float delta){
        body.run();
        return true;
    }
}