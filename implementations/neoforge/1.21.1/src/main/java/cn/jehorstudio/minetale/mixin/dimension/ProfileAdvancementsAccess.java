package cn.jehorstudio.minetale.mixin.dimension;

import java.util.Set;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerAdvancements.class)
public interface ProfileAdvancementsAccess {
    /** 恢复客户端需要重发当前可见进度，原版将可见集合保存为私有字段 */
    @Accessor("visible")
    Set<AdvancementHolder> minetale$visible();
}
