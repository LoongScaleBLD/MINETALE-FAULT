package cn.jehorstudio.minetale.kernel.sync.client;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.DataKey;

import java.util.concurrent.CompletableFuture;

@CapabilityContract(side = RuntimeSide.CLIENT, requirement = Requirement.REQUIRE)
public interface RequestServer {
    <Q, R> CompletableFuture<R> request(DataKey<Q, R> key, Q query);
}
