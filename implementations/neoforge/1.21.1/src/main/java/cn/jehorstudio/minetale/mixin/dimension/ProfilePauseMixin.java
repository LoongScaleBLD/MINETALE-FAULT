package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.ProfileWorld;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class ProfilePauseMixin {
    /** 原版暂停菜单确认退出后会直接断开并打开标题界面，在此处转入地底世界返回流程。 */
    @Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
    private void minetale$leave(CallbackInfo ci) { if (ProfileWorld.leaveFromMenu()) ci.cancel(); }
}
