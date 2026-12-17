package cn.jehorstudio.minetale.kernel.dimension.event;

import cn.jehorstudio.minetale.kernel.contract.CrossSide;
import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.dimension.DimensionProfile;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.UUID;

@CrossSide("leave_underground")
@EventContract(side = RuntimeSide.INTEGRATED, requirement = Requirement.REQUIRE)
public record PlayerLeaveUnderground(UUID playerID, DimensionProfile profile) {
}
