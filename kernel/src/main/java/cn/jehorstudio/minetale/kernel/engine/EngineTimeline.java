package cn.jehorstudio.minetale.kernel.engine;

import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.timeline.Timeline;

public class EngineTimeline extends Timeline {
    public EngineTimeline(int stepsPerSecond) {
        super(stepsPerSecond, RuntimeSide.CLIENT, null);
    }
}
