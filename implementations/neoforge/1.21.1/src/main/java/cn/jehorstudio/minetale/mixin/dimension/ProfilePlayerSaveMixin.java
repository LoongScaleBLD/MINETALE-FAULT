package cn.jehorstudio.minetale.mixin.dimension;

import cn.jehorstudio.minetale.dimension.ParkedPlayer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerDataStorage.class)
public abstract class ProfilePlayerSaveMixin {
    /** 自动存档也会保存驻留玩家，只改写写盘的位置字段，使重启后的玩家回到来源世界。 */
    @ModifyExpressionValue(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;saveWithoutId(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag minetale$saveOrigin(CompoundTag data, Player player) {
        if (player instanceof ServerPlayer owner && owner.connection != null) {
            var parked = ParkedPlayer.get(owner.connection.getConnection());
            if (parked != null) parked.saveOrigin(data);
        }
        return data;
    }
}
