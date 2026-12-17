package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.ParkedPlayer;
import net.minecraft.network.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.server.network.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ProfilePacketMixin {
    /** 世界和其他模组可能向驻留玩家发送游戏包，在游戏监听器的发送入口拦截，同时放行切换协议的通知 */
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V", at = @At("HEAD"), cancellable = true)
    private void minetale$parked(Packet<?> packet, PacketSendListener listener, CallbackInfo ci) {
        if ((Object)this instanceof ServerGamePacketListenerImpl game && !(packet instanceof ClientboundStartConfigurationPacket)) {
            var parked = ParkedPlayer.get(game.getConnection());
            if (parked != null && parked.holdingPackets()) ci.cancel();
        }
    }
}
