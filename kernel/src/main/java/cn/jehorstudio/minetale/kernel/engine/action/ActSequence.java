package cn.jehorstudio.minetale.kernel.engine.action;

import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.actions.ParallelAction;

public class ActSequence extends ParallelAction {
    private int index;

    public static Action actSequence(Action... actions){
        var sequence = new ActSequence();

        for (var action:actions){
            sequence.addAction(action);
        }

        return sequence;
    }

    @Override
    public boolean act(float delta){
        var actions = getActions();

        while (index<actions.size){
            if (!actions.get(index).act(delta)){
                return false;
            }

            index++;
        }

        return true;
    }

    @Override
    public void restart(){
        super.restart();
        index=0;
    }
}
