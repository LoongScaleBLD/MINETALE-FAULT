package cn.jehorstudio.minetale.mixin.entity;

import cn.jehorstudio.minetale.lib.entity.MinecraftProxyEntity;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.world.entity.Entity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;

@Mixin(EntitySelector.class)
public abstract class EntitySelectorMixin {
    /** 在排序和数量限制前排除代理实体，避免代理实体占用选择器名额 */
    @ModifyReturnValue(method = "getPredicate", at = @At("RETURN"))
    private Predicate<Entity> excludeProxyFromPredicate(Predicate<Entity> predicate) {
        return predicate.and(entity -> !(entity instanceof MinecraftProxyEntity));
    }

    /** UUID 选择器直接查询世界，绕过通用谓词，只需过滤这一次查询的结果。 */
    @ModifyExpressionValue(method = "findEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getEntity(Ljava/util/UUID;)Lnet/minecraft/world/entity/Entity;"))
    private Entity excludeProxyByUuid(Entity entity) {
        return entity instanceof MinecraftProxyEntity ? null : entity;
    }
}
