package cn.jehorstudio.minetale.kernel.actor.player.events;

import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.UUID;

/**
 * 玩家离开世界时触发的事件
 * */
@EventContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
@EventContract(side = RuntimeSide.CLIENT,requirement = Requirement.REQUIRE)
public record PlayerLeaveEvent(UUID playerID) {
}
