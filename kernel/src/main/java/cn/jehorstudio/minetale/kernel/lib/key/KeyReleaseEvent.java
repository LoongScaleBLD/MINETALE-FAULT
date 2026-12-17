package cn.jehorstudio.minetale.kernel.lib.key;

import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

@EventContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public record KeyReleaseEvent(InputKey key) {
}
