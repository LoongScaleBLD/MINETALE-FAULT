package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.*;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.mojang.authlib.GameProfile;

@Mixin(MinecraftServer.class)
public abstract class ProfileServerMixin {
    /** 原版根据这次遍历创建并加载各维度，在遍历结果中补入空维度可沿用原版加载流程。 */
    @ModifyExpressionValue(method = "createLevels", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Registry;entrySet()Ljava/util/Set;"))
    private Set<Map.Entry<ResourceKey<LevelStem>, LevelStem>> minetale$addPlaceholder(Set<Map.Entry<ResourceKey<LevelStem>, LevelStem>> stems) {
        var server = (MinecraftServer)(Object)this;
        if (stems.stream().anyMatch(entry -> entry.getKey().location().equals(DimensionRegistry.UNDERGROUND.location()))) return stems;
        var access = server.registryAccess();
        var settings = new FlatLevelGeneratorSettings(Optional.of(HolderSet.direct(List.of())),
                access.registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.THE_VOID), List.of());
        var key = DimensionRegistry.UNDERGROUND.location();
        var type = access.registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, key));
        var result = new LinkedHashSet<>(stems);
        result.add(Map.entry(ResourceKey.create(Registries.LEVEL_STEM, key), new LevelStem(type, new FlatLevelSource(settings))));
        return result;
    }

    /** 命令源从服务端查询权限等级，临时存档主人的等级取自来源服快照。 */
    @Inject(method = "getProfilePermissions", at = @At("HEAD"), cancellable = true)
    private void minetale$permission(GameProfile profile, CallbackInfoReturnable<Integer> ci) {
        var server = (MinecraftServer)(Object)this;
        var level = server.getLevel(DimensionRegistry.UNDERGROUND);
        if (level != null && level.getChunkSource().getGenerator() instanceof UndergroundChunkGenerator generator
                && server.isSingleplayerOwner(profile)) ci.setReturnValue(generator.permission);
    }
}
