package cn.jehorstudio.minetale.kernel.actor.player.soul.events;

import cn.jehorstudio.minetale.kernel.contract.CrossSide;
import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.UUID;

@CrossSide("soul_recall")
@EventContract(side = RuntimeSide.SERVER,requirement = Requirement.REQUIRE)
public record SoulRecallEvent(UUID playerID) {
}
