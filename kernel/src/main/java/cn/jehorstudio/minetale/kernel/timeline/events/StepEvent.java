package cn.jehorstudio.minetale.kernel.timeline.events;

import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

/**
 * Kernel中每Step触发一次的事件
 * */
@EventContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
@EventContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public record StepEvent(
        long step,
        double fixedDeltaTime,
        double realDeltaTime
){}
