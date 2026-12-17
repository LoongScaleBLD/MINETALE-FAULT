package cn.jehorstudio.minetale.kernel.actor.player.access;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import org.joml.Vector3dc;

/**
 * 获取相对玩家模型的偏移值，用于精准定位某个部位的起点
 * */
@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public interface PlayerModelOffsetAccess {

    Vector3dc chestPositionOffset();

    Vector3dc headPositionOffset();

}
