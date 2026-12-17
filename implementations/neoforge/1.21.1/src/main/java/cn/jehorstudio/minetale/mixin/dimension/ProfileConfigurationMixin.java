package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.ParkedPlayer;
import net.minecraft.network.*;
import net.minecraft.server.network.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationPacketListenerImpl.class)
public abstract class ProfileConfigurationMixin {
    /** 配置完成后原版会执行新玩家登录，须在重复登录检查前接回原玩家 */
    @Inject(method = "handleConfigurationFinished", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getPlayerList()Lnet/minecraft/server/players/PlayerList;"), cancellable = true)
    private void minetale$resume(CallbackInfo ci) {
        var listener = (ServerConfigurationPacketListenerImpl)(Object)this;
        var parked = ParkedPlayer.get(listener.getConnection());
        if (parked != null) {
            parked.resume();
            ci.cancel();
        }
    }

    /** 配置阶段断线只通知配置监听器，须交还玩家连接以还原位置并保存 */
    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void minetale$disconnect(DisconnectionDetails details, CallbackInfo ci) {
        var parked = ParkedPlayer.get(((ServerConfigurationPacketListenerImpl)(Object)this).getConnection());
        if (parked != null) parked.disconnected(details);
    }
}
