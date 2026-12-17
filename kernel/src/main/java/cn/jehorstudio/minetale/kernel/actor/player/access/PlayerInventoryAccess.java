package cn.jehorstudio.minetale.kernel.actor.player.access;

import cn.jehorstudio.minetale.kernel.capability.ItemContainer;
import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.UUID;

@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public interface PlayerInventoryAccess {
    ItemContainer getInventory(UUID playerID);

    //返回玩家手中的物品
    ItemInstance holdingItem(UUID playerID);

    //玩家手持的物品处在哪个槽位
    int holdingSlot(UUID playerID);
}
