package cn.jehorstudio.minetale.capabilities.access.player;

import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerModelOffsetAccess;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public class PlayerModelOffsetAccessImplementation implements PlayerModelOffsetAccess {

    //原版玩家模型的实际渲染比例是 0.9375
    private static final double PIXEL = 0.9375 / 16.0;

    @Override
    public Vector3dc chestPositionOffset(){
        return new Vector3d(
                0,
                20.5 * PIXEL,
                2.0 * PIXEL
        );
    }

    @Override
    public Vector3dc headPositionOffset(){
        return new Vector3d(
                0,
                28.0 * PIXEL,
                0
        );
    }
}
