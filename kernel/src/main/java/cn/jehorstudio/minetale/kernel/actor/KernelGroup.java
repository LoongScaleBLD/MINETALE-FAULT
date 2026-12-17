package cn.jehorstudio.minetale.kernel.actor;

import cn.jehorstudio.minetale.kernel.timeline.Timeline;
import com.badlogic.gdx.scenes.scene2d.Group;

public class KernelGroup extends Group {
    @Override
    protected void childrenChanged(){
        super.childrenChanged();

        Group root = this;

        while (root.getParent()!=null){
            root=root.getParent();
        }

        if (root instanceof Timeline timeline){
            timeline.actorTreeChanged();
        }
    }
}
