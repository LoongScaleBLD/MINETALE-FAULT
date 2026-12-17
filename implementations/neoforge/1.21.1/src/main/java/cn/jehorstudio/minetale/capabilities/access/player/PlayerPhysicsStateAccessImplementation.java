package cn.jehorstudio.minetale.capabilities.access.player;

import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerPhysicsStateAccess;
import cn.jehorstudio.minetale.kernel.actor.player.PlayerInfo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.UUID;

public final class PlayerPhysicsStateAccessImplementation implements PlayerPhysicsStateAccess {
    private final MinecraftServer server;

    public PlayerPhysicsStateAccessImplementation(MinecraftServer server){
        this.server=server;
    }

    @Override
    public PlayerInfo.PlayerPhysicsSnapshot read(UUID playerID){

        ServerPlayer player = server.getPlayerList().getPlayer(playerID);

        if (player==null){
            throw new RuntimeException("没有找到玩家: "+playerID);
        }

        Vec3 position = player.position();

        //从Minecraft运动向量换算成 方块/秒
        Vec3 motion = player.getDeltaMovement();
        Vector3d velocity = new Vector3d(
                motion.x,
                motion.y,
                motion.z
        ).mul(20.0);

        //Minecraft使用的角度单位是度°， JOML 使用弧度
        double bodyYaw = Math.toRadians(player.yBodyRot);
        double viewYaw = Math.toRadians(player.getYRot());
        double viewPitch = Math.toRadians(player.getXRot());

        //身体朝向
        Quaterniond bodyRotation = new Quaterniond().rotationY(-bodyYaw);

        Quaterniond viewerRotation = new Quaterniond()
                .rotationYXZ(-viewYaw, viewPitch, 0.0);

        return new PlayerInfo.PlayerPhysicsSnapshot(
                new Vector3d(position.x, position.y, position.z),
                velocity,
                bodyRotation,
                viewerRotation
        );
    }
}
