package cn.jehorstudio.minetale.kernel.actor.player.soul;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.actor.player.events.OnItemTossEvent;
import cn.jehorstudio.minetale.kernel.actor.player.events.TryUseEvent;
import cn.jehorstudio.minetale.kernel.actor.player.soul.events.SoulRecallEvent;
import cn.jehorstudio.minetale.kernel.dimension.DimensionAccess;
import cn.jehorstudio.minetale.kernel.dimension.transition.InitialState;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;
import org.greenrobot.eventbus.Subscribe;
import org.joml.Vector3d;

import java.util.Objects;
import java.util.UUID;

public class Soul extends Actor {

    public Soul(UUID ownerID){
        physics=new SoulPhysics(ownerID);
        soulInfo=new SoulInfo(ownerID);
    }

    private final SoulPhysics physics;
    private final SoulInfo soulInfo;
    private final SoulActions action=new SoulActions(this);

    public SoulInfo info(){return soulInfo;}
    public SoulPhysics physics(){return physics;}
    public SoulActions action(){return action;}

    @Override
    public void act(float delta){
        super.act(delta);

        physics.updateMotion(delta);
        action.syncEntity();
        action.checkInventory();
    }

    @Subscribe
    public void tryDrop(OnItemTossEvent event){
        if  (!event.player().info().playerID().equals(soulInfo.ownerID())) return;

        // 既然手上拿的是SOUL物品，就不必再校验Soul状态了
        if (Objects.equals(event.item().prototype().ID, ItemRegistry.SOUL.ID)){
            if (action.requestSoulPop(event.player())){
                event.spawnControl().setSuppress();
            }
        }
    }

    @Subscribe
    public void receiveRecall(SoulRecallEvent event){
        addAction(
                new Action() {
                    @Override
                    public boolean act(float delta) {
                        action.recall();
                        return true;
                    }
                }
        );
    }

    //TODO: 临时的，以后要删
    @Subscribe
    public void tpToDimension(TryUseEvent event){
        if (!soulInfo.ownerID().equals(event.player().info().playerID())) return;
        if (Objects.equals(event.holdingItem().prototype().ID, ItemRegistry.SOUL.ID)){
            var access= KernelRuntime.current().bindings().capability(DimensionAccess.class);
            var playerID = event.player().info().playerID();

            if (access.inUndergroundDimension(playerID)){
                access.leaveProfile(playerID);
            }else {
                access.joinProfile(playerID,
                        new InitialState(
                                new Vector3d(),//暂时恒为原点
                                event.player().info().physicsSnapshot().bodyRotation(),
                                event.player().info().physicsSnapshot().viewerRotation()
                        )
                        );
            }
        }
    }
}
