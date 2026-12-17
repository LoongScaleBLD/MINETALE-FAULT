package cn.jehorstudio.minetale.mixin.dimension;

import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PlayerList.class)
public interface ProfilePlayerListAccess {
    /** 恢复客户端计分板时复用原版的完整同步方法，该方法仅对本包和子类开放。 */
    @Invoker("updateEntireScoreboard")
    void minetale$sendScoreboard(ServerScoreboard scoreboard, ServerPlayer player);
}
