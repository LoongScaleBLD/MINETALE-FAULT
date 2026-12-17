package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

@CapabilityContract(side = RuntimeSide.SERVER,requirement = Requirement.REQUIRE)
public interface BuildAccess {
    /**
     * 在当前世界生成区块内放置建筑的相交部分
     * <p>每个相交区块的 feature 阶段各调用一次，并提交相同的完整 BuildingBox
     */
    void build(BuildingBox box);
}
