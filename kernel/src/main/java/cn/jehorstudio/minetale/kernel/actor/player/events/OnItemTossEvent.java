package cn.jehorstudio.minetale.kernel.actor.player.events;

import cn.jehorstudio.minetale.kernel.actor.player.Player;
import cn.jehorstudio.minetale.kernel.contract.EventContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

/**
 * 玩家尝试丢出物品时触发。
 * 触发范围：丢弃键丢出、由GUI引发的丢出等。
 * */
@EventContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
public record OnItemTossEvent(
        Player player,
        ItemInstance item, //丢了什么物品
        SpawnControl spawnControl //是否生成掉落物
) {
    public static final class SpawnControl{
        private boolean suppressed = false;

        public void setSuppress(){suppressed=true;}

        public boolean isSuppressed(){return suppressed;}
    }
}
