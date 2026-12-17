package cn.jehorstudio.minetale.kernel.sync.client;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.SendKey;
import cn.jehorstudio.minetale.kernel.sync.CrossSideEvents;

@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public interface SendToServer {
    default <E> void send(E event) {
        send(CrossSideEvents.keyFor(event, RuntimeSide.SERVER), event);
    }

    <E> void send(SendKey<E> key, E event);
}
