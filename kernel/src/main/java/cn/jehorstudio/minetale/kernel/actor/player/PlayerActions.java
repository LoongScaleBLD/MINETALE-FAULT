package cn.jehorstudio.minetale.kernel.actor.player;

import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerPhysicsStateAccess;
import cn.jehorstudio.minetale.kernel.capability.Access;

public class PlayerActions {
    private final Player player;

    PlayerActions(Player player){this.player=player;}

    public void updateState(){
        player.info().physicsSnapshot= Access.get(PlayerPhysicsStateAccess.class).read(player.info().playerID());
    }
}
