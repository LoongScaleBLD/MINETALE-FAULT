package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.ProfileWorld;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.util.LogicalSidedProvider;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.nio.file.Path;

/** NeoForge 共用一份服务端配置和服务端引用。临时世界沿用局域网配置，停止时归还引用。 */
@Mixin(ServerLifecycleHooks.class)
public abstract class ProfileLifecycleMixin {
    @Shadow private static MinecraftServer currentServer;

    @ModifyReturnValue(method = "getCurrentServer", at = @At("RETURN"))
    private static MinecraftServer minetale$current(MinecraftServer foreground) {
        var lan = ProfileWorld.backgroundLan();
        return lan != null && lan.isSameThread() ? lan : foreground;
    }

    @WrapWithCondition(method = "handleServerAboutToStart", at = @At(value = "INVOKE", target = "Lnet/neoforged/fml/config/ConfigTracker;loadConfigs(Lnet/neoforged/fml/config/ModConfig$Type;Ljava/nio/file/Path;Ljava/nio/file/Path;)V"))
    private static boolean minetale$load(ConfigTracker tracker, ModConfig.Type type, Path base, Path overrides) {
        return ProfileWorld.backgroundLan() == null;
    }

    @WrapWithCondition(method = "handleServerStopped", at = @At(value = "INVOKE", target = "Lnet/neoforged/fml/config/ConfigTracker;unloadConfigs(Lnet/neoforged/fml/config/ModConfig$Type;)V"))
    private static boolean minetale$unload(ConfigTracker tracker, ModConfig.Type type, MinecraftServer server) {
        var lan = ProfileWorld.backgroundLan();
        return lan == null || lan == server;
    }

    @Inject(method = "handleServerStarted", at = @At("HEAD"))
    private static void minetale$queues(MinecraftServer server, CallbackInfo ci) {
        if (ProfileWorld.backgroundLan() != null) LogicalSidedProvider.setServer(ServerLifecycleHooks::getCurrentServer);
    }

    @Inject(method = "handleServerStopped", at = @At("RETURN"))
    private static void minetale$restore(MinecraftServer stopped, CallbackInfo ci) {
        var lan = ProfileWorld.backgroundLan();
        if (lan != null && lan != stopped) {
            currentServer = lan;
            LogicalSidedProvider.setServer(() -> lan);
        }
    }
}
