package cn.jehorstudio.minetale.kernel.actor.player.events;

import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.kernel.actor.player.Player;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

/**
 * 玩家尝试使用某物时触发的事件
 * */
//TODO: 以后应该改成REQUIRE，现在暂时没有实际需求所以暂缓
@EventContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
@EventContract(side = RuntimeSide.CLIENT, requirement = Requirement.OPTIONAL)
public record TryUseEvent(Player player, ItemInstance holdingItem) {
}
