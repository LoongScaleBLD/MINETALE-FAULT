package cn.jehorstudio.minetale.kernel.engine.render.event;

import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

@EventContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public record WindowSizeChanged(int width, int height) {
}
