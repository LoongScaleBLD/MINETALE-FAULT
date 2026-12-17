package cn.jehorstudio.minetale.kernel.actor.player.access;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.actor.player.PlayerInfo;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.UUID;

@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
public interface PlayerPhysicsStateAccess{
    PlayerInfo.PlayerPhysicsSnapshot read(UUID player);
}
