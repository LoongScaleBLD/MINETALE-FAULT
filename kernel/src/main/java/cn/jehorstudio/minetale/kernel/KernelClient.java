package cn.jehorstudio.minetale.kernel;

import cn.jehorstudio.minetale.kernel.actor.KernelGroup;
import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerInventoryAccess;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerJoinEvent;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerLeaveEvent;
import cn.jehorstudio.minetale.kernel.actor.player.soul.events.SoulRecallEvent;
import cn.jehorstudio.minetale.kernel.engine.EngineRuntime;
import cn.jehorstudio.minetale.kernel.capability.Access;
import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.kernel.lib.key.InputKey;
import cn.jehorstudio.minetale.kernel.lib.key.InputStateAccess;
import cn.jehorstudio.minetale.kernel.lib.key.KeyPressEvent;
import cn.jehorstudio.minetale.kernel.lib.key.KeyReleaseEvent;
import cn.jehorstudio.minetale.kernel.sync.client.SendToServer;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import org.greenrobot.eventbus.Subscribe;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.UUID;

/**
 * Client Runtime 创建的客户端管理设施
 * */
public class KernelClient extends KernelGroup {
    private UUID clientID=null;//客户端的clientID与玩家UUID一致
    private EngineRuntime battle;

    @Subscribe
    public void whenLogin(PlayerJoinEvent event){
        clientID=event.playerID();
    }

    @Subscribe
    public void whenLogout(PlayerLeaveEvent event){
        clientID=null;
        if (battle!=null){
            battle.finish();
            battle=null;
        }
    }

    @Override
    public void act(float deltaT){
        if (battle!=null && !battle.running()){
            battle.finish();
            battle=null;
        }
        super.act(deltaT);
    }

    @Subscribe
    public void onPress(KeyPressEvent event){
        ItemInstance holdingItem = Access.get(PlayerInventoryAccess.class).holdingItem(clientID);

        // 空手长按0.8s召回
        if (holdingItem==null){
            holdingKeyAction(InputKey.USE, 0.8f, event,
                    ()->{
                        Access.get(SendToServer.class).send(new SoulRecallEvent(clientID));
                    }
            );
        }

        //战斗测试
        if (event.key()==InputKey.BATTLE_TEST && battle==null){
            LogMineTale.LOGGER.info("尝试进入战斗...");

            try {
                Path example = Path.of(
                        "../../../../kernel/src/main/resources/assets/play/example"
                ).toAbsolutePath().normalize();
                battle = EngineRuntime.load(example);

                battle.start();
            } catch (Exception e){
                battle=null;
                LogMineTale.LOGGER.error("PLAY启动失败",e);
            }
        }
        if (event.key()==InputKey.CANCEL && battle!=null){
            LogMineTale.LOGGER.info("尝试结束战斗...");
            battle.finish();
            battle = null;
        }
    }

    @Subscribe
    public void onRelease(KeyReleaseEvent event){
        cancelHolding(InputKey.USE, event);
    }

    private EnumMap<InputKey, Action> holdActions = new EnumMap<>(InputKey.class);

    private void holdingKeyAction(InputKey key, float holdingTime, KeyPressEvent event ,Runnable action){
        if (event.key() != key || holdActions.containsKey(key)) return;

        Action holdAction = Actions.sequence(
                Actions.delay(holdingTime),
                Actions.run(action)
        );

        holdActions.put(key, holdAction);
        addAction(holdAction);
    }

    private void cancelHolding(InputKey key, KeyReleaseEvent event){
        if (event.key()!=key) return;

        Action holdAction = holdActions.remove(key);

        if (holdAction != null){
            removeAction(holdAction);
        }
    }

    private boolean inquiryKey(InputKey key){
        return Access.get(InputStateAccess.class).isPressed(key);
    }
}
