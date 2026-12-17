package cn.jehorstudio.minetale.kernel.actor.player.soul;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.actor.player.Player;
import cn.jehorstudio.minetale.kernel.capability.Access;
import cn.jehorstudio.minetale.kernel.lib.entity.EntityInitialSnapshot;
import cn.jehorstudio.minetale.kernel.lib.entity.ProxyEntity;
import cn.jehorstudio.minetale.kernel.lib.entity.render.EntityStateSnapshot;
import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerInventoryAccess;
import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerModelOffsetAccess;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.List;

public class SoulActions {
    private final Soul soul;
    SoulActions(Soul soul){this.soul=soul;}

    /**
     * SOUL在每步都会检查自身状态，并决定是删除SOUL物品还是添加物品
     * 所以其他时候只需要设置它的状态即可，不需要再重复删除或添加一次
     * */
    void checkInventory(){
        //每step更新一次背包内容，用于后续判断soul在背包里的状态
        var inventory = Access.get(PlayerInventoryAccess.class)
                .getInventory(soul.info().ownerID());
        var handSlot = Access.get(PlayerInventoryAccess.class).holdingSlot(soul.info().ownerID());

        //未激活或SOUL在空间中的状态下不能持有SOUL物品
        if(!soul.info().activation() || soul.info().state()== SoulInfo.States.IN_SPACE){

            List<Integer> soulList =
                    inventory.find(ItemRegistry.SOUL.ID);
            if (soulList!=null){
                for (int index:soulList){
                    inventory.remove(index,ItemRegistry.SOUL.ID,inventory.get(index).getCount());
                }
            }
        }

        //激活了并且SOUL的状态是位于玩家身上时，如果仍然没有SOUL就会放一个进来，优先放主手上
        if (soul.info().activation()
                && soul.info().state() == SoulInfo.States.IN_PLAYER
                && inventory.find(ItemRegistry.SOUL.ID).isEmpty()
        ){
            if (inventory.add(new ItemInstance(ItemRegistry.SOUL), handSlot)==0){
                if (inventory.add(new ItemInstance(ItemRegistry.SOUL))==0){
                    requestSoulPop(KernelRuntime.current().playerMap().getFromUUID(soul.info().ownerID()));
                    /*仍然没有，尝试往背包里添加还失败了，就主动触发一次弹出
                     * 应该不太可能发生这种事情吧 (＃°Д°)
                     * */
                }

            }
        }
    }

    private static final double DROP_ACCELERATION = 400;

    public boolean requestSoulPop(Player player) {
        if (soul.info().state()==SoulInfo.States.IN_SPACE) return false;
        var playerSnapshot = player.info().physicsSnapshot();

        Vector3dc chestOffset = Access.get(PlayerModelOffsetAccess.class).chestPositionOffset();
        chestOffset = playerSnapshot.bodyRotation().transform(chestOffset, new Vector3d());

        soul.physics().position()
                .set(playerSnapshot.position())
                .add(chestOffset);

        //继承玩家速度
        soul.physics().forceSetVelocity(playerSnapshot.velocity());

        //沿玩家视角方向施加短暂加速度
        var direction = playerSnapshot.viewerRotation().transformPositiveZ(new Vector3d()).normalize();
        soul.physics().acceleration()
                .fma(DROP_ACCELERATION, direction);

        return spawnInSpace(new EntityStateSnapshot(
                new Vector3d(soul.physics().position()),
                new Quaterniond(soul.physics().rotation),
                new Vector3d(1.0, 1.0, 1.0)
        ));
    }

    public boolean spawnInSpace(EntityStateSnapshot snapshot){
        if (soul.info().state()==SoulInfo.States.IN_SPACE) return false;
        EntityInitialSnapshot init = new EntityInitialSnapshot(
                snapshot,
                Model.ObjModel.SOUL,
                true,
                soul.info().color().color()
        );

        if (!Access.get(ProxyEntity.class).createProxyEntity(
                soul.info().ownerID(),
                soul.info().ownerID(),
                init)) return false;
        soul.info().setState(SoulInfo.States.IN_SPACE);
        return true;
    }

    void syncEntity(){
        //在空间中时同步实体状态
        if (soul.info().state()== SoulInfo.States.IN_SPACE){
            var snapshot = new EntityStateSnapshot(
                    new Vector3d(soul.physics().position()),
                    new Quaterniond(soul.physics().rotation),
                    new Vector3d(1.0,1.0,1.0));
            Access.get(ProxyEntity.class).setTransform(soul.info().ownerID(),snapshot);
        }
    }

    void recall(){
        soul.info().setState(SoulInfo.States.IN_PLAYER);

        Access.get(ProxyEntity.class).removeProxyEntity(soul.info().ownerID());
        //如果实体已经消失了可能会失败，但无所谓不重要
    }
}
