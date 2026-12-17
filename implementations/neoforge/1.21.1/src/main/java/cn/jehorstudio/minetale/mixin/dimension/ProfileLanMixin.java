package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.ProfileWorld;
import net.minecraft.client.server.IntegratedServer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IntegratedServer.class)
public abstract class ProfileLanMixin {
    /** 前台临时世界的暂停菜单只控制前台服务端，局域网原世界继续处理玩家和区块。 */
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isPaused()Z"))
    private boolean minetale$pauseForeground(boolean paused) {
        return paused && (Object)this != ProfileWorld.backgroundLan();
    }

    /** 菜单和发布命令共用此入口，在临时世界创建监听端口前拒绝发布 */
    @Inject(method = "publishServer", at = @At("HEAD"), cancellable = true)
    private void minetale$disableLan(CallbackInfoReturnable<Boolean> ci) {
        if (ProfileWorld.temporaryWorld()) ci.setReturnValue(false);
    }
}
