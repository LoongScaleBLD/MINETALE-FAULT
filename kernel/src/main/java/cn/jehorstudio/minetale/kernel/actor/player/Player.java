package cn.jehorstudio.minetale.kernel.actor.player;

import cn.jehorstudio.minetale.kernel.actor.KernelGroup;
import cn.jehorstudio.minetale.kernel.actor.player.soul.Soul;

import java.util.UUID;

public class Player extends KernelGroup {
    private final PlayerInfo info;
    private final Soul soul;
    private final PlayerActions action;

    public Player(UUID playerID){
        info=new PlayerInfo(playerID);
        soul=new Soul(playerID);
        action=new PlayerActions(this);
        addActor(soul);
    }

    public Soul soul() {return soul;}
    public PlayerInfo info(){return info;}
    public PlayerActions action(){return action;}

    @Override
    public void act(float delta){
        action.updateState();
        super.act(delta);
    }
}
