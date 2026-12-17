package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.ParkedPlayer;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ProfileGameListenerMixin {
    /** 切换配置协议会移除在线玩家，驻留连接只跳过这一次移除调用 */
    @WrapWithCondition(method = "switchToConfig", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;removePlayerFromWorld()V"))
    private boolean minetale$keepPlayer(ServerGamePacketListenerImpl listener) {
        return ParkedPlayer.get(listener.getConnection()) == null;
    }

    /** 配置确认前断线由游戏监听器处理，须在原版保存玩家前还原来源位置 */
    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void minetale$restoreOnDisconnect(CallbackInfo callback) {
        var parked = ParkedPlayer.get(((ServerGamePacketListenerImpl)(Object)this).getConnection());
        if (parked != null) parked.abandon();
    }

    /** 配置协议就绪后才能发送快照和进入事件 */
    @Inject(method = "handleConfigurationAcknowledged", at = @At("RETURN"))
    private void minetale$openProfile(CallbackInfo callback) {
        var parked = ParkedPlayer.get(((ServerGamePacketListenerImpl)(Object)this).getConnection());
        if (parked != null) parked.configured();
    }
}
