package cn.jehorstudio.minetale.kernel.lib.key;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public interface InputStateAccess {
    boolean isPressed(InputKey key);
}
