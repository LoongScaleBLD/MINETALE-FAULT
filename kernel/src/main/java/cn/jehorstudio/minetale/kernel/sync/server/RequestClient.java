package cn.jehorstudio.minetale.kernel.sync.server;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.DataKey;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
public interface RequestClient {
    <Q, R> CompletableFuture<R> request(UUID player, DataKey<Q, R> key, Q query);
}
