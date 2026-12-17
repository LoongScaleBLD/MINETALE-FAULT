package cn.jehorstudio.minetale.kernel.sync.server;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.SendKey;
import cn.jehorstudio.minetale.kernel.sync.CrossSideEvents;

import java.util.UUID;

@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
public interface SendToClient {
    default <E> void send(UUID clientID, E event) {
        send(clientID, CrossSideEvents.keyFor(event, RuntimeSide.CLIENT), event);
    }

    <E> void send(UUID clientID ,SendKey<E> key, E event);
}
