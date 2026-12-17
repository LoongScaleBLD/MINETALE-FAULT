package cn.jehorstudio.minetale.kernel.engine.render.capability;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public interface RenderContextAccess {
    /**
     * 获取当前游戏的窗口大小
     * */
    int width_window();
    int height_window();
}
