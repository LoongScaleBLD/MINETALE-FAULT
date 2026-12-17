package cn.jehorstudio.minetale.kernel.dimension;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.capability.Access;
import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.dimension.event.PlayerJoinUnderground;
import cn.jehorstudio.minetale.kernel.dimension.event.PlayerLeaveUnderground;
import cn.jehorstudio.minetale.kernel.dimension.transition.InitialState;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.SendToIntegrated;

import java.util.UUID;

@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.OPTIONAL)
public interface DimensionAccess {
    /**
     * 使游戏中的玩家加入某个地底世界实例
     * <p>在Implementation中的过程是：</p>
     * <p>→玩家退出远程服务器</p>
     * <p>→保持远程连接不中断</p>
     * <p>→从远程服务器获取数据，在客户端创建内部存档</p>
     * <P>→内部存档中注册地底世界维度，然后加入</P>
     * <P>→持续维持连接，与远程服务端通讯</P>
     * */
    void enterUnderground(UUID playerID, InitialState initialState, Runnable sendJoin);

    default void joinProfile(UUID playerID, InitialState initialState){
        var profile = KernelRuntime.current().dimensionManager().profiles().get(playerID);
        var sender = Access.get(SendToIntegrated.class);
        enterUnderground(playerID, initialState, () -> sender.send(playerID, new PlayerJoinUnderground(playerID, profile)));
    }

    /**
     * 使游戏中的玩家离开地底世界，回到远程服务端
     * */
    void leaveUnderground(UUID playerID);

    default void leaveProfile(UUID playerID){
        var profile = KernelRuntime.current().dimensionManager().profiles().get(playerID);
        Access.get(SendToIntegrated.class)
                .send(playerID, new PlayerLeaveUnderground(playerID, profile));
        leaveUnderground(playerID);
    }

    boolean inUndergroundDimension(UUID playerID);
}
