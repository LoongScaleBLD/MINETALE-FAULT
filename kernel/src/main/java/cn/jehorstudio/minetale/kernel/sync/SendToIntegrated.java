package cn.jehorstudio.minetale.kernel.sync;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.UUID;

@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
public interface SendToIntegrated {
    <E> void send(UUID playerID, E event);
}
