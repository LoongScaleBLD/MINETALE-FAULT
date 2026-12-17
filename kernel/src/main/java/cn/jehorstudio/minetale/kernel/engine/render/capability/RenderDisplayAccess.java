package cn.jehorstudio.minetale.kernel.engine.render.capability;

import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public interface RenderDisplayAccess {
    DisplayTarget target() throws GpuCompatibilityException;
    void importGeneration(OutputGeneration generation) throws GpuCompatibilityException;
    void show(DisplaySession session);
    void hide(DisplaySession session);
}
