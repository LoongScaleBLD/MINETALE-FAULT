package cn.jehorstudio.minetale.mixin.dimension;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 客户端只保存一个前台服务端引用；创建临时世界前摘下局域网服，返回时接回同一实例。 */
@Mixin(Minecraft.class)
public interface ProfileClientAccess {
    @Accessor("singleplayerServer") void minetale$server(IntegratedServer server);
    @Accessor("isLocalServer") void minetale$local(boolean local);
}
