package cn.jehorstudio.minetale.capabilities.access.player;

import cn.jehorstudio.minetale.kernel.capability.ItemContainer;
import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;
import cn.jehorstudio.minetale.kernel.actor.player.access.PlayerInventoryAccess;
import cn.jehorstudio.minetale.lib.item.ItemAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

import java.util.Objects;
import java.util.UUID;

public final class PlayerInventoryAccessImplementation implements PlayerInventoryAccess {
    private final MinecraftServer server;

    public PlayerInventoryAccessImplementation(){
        this(null);
    }

    public PlayerInventoryAccessImplementation(MinecraftServer server){
        this.server = server;
    }

    @Override
    public ItemContainer getInventory(UUID playerID){
        return new PlayerInventory(getPlayer(playerID).getInventory());
    }

    @Override
    public ItemInstance holdingItem(UUID playerID){
        ItemStack stack = getPlayer(playerID).getMainHandItem();
        return stack.isEmpty() ? null : ItemAdapter.toKernel(stack);
    }

    @Override
    public int holdingSlot(UUID playerID){
        return getPlayer(playerID).getInventory().selected;
    }

    private Player getPlayer(UUID playerID){
        if (server == null){
            return ClientAccess.getPlayer(playerID);
        }
        ServerPlayer player = server.getPlayerList().getPlayer(playerID);
        if (player == null){
            throw new IllegalArgumentException("没有找到玩家: " + playerID);
        }
        return player;
    }

    private static final class ClientAccess {
        private static Player getPlayer(UUID playerID){
            var level = Minecraft.getInstance().level;
            Player player = level == null ? null : level.getPlayerByUUID(playerID);
            if (player == null){
                throw new IllegalArgumentException("没有找到玩家: " + playerID);
            }
            return player;
        }
    }

    private static final class PlayerInventory implements ItemContainer {
        private final Inventory inventory;
        private final InvWrapper handler;

        private PlayerInventory(Inventory inventory){
            this.inventory = inventory;
            this.handler = new InvWrapper(inventory);
        }

        @Override
        public int size(){
            return inventory.getContainerSize();
        }

        @Override
        public ItemInstance get(int slotIndex){
            Objects.checkIndex(slotIndex, size());
            ItemStack stack = inventory.getItem(slotIndex);
            return stack.isEmpty() ? null : ItemAdapter.toKernel(stack);
        }

        @Override
        public int remove(int slotIndex, String itemID, int count){
            if (inventory.player.level().isClientSide) return 0;
            Objects.checkIndex(slotIndex, size());
            ItemStack stack = inventory.getItem(slotIndex);
            if (count <= 0 || stack.isEmpty()
                    || !BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(itemID)){
                return 0;
            }
            int removed = inventory.removeItem(slotIndex, count).getCount();
            if (removed > 0) inventory.setChanged();
            return removed;
        }

        /**自动加入主背包，优先合并已有堆叠；返回实际加入数量。*/
        @Override
        public int add(ItemInstance item){
            if (inventory.player.level().isClientSide) return 0;
            ItemStack remaining = toStack(item);
            for (int pass = 0; pass < 2 && !remaining.isEmpty(); pass++){
                for (int slot = 0; slot < inventory.items.size() && !remaining.isEmpty(); slot++){
                    if (inventory.getItem(slot).isEmpty() == (pass == 1)){
                        remaining = handler.insertItem(slot, remaining, false);
                    }
                }
            }
            return item.getCount() - remaining.getCount();
        }

        /**指定槽位加入，保留已有物品及其组件；返回实际加入数量。*/
        @Override
        public int add(ItemInstance item, int slotIndex){
            if (inventory.player.level().isClientSide) return 0;
            Objects.checkIndex(slotIndex, size());
            ItemStack remaining = handler.insertItem(slotIndex, toStack(item), false);
            return item.getCount() - remaining.getCount();
        }

        private static ItemStack toStack(ItemInstance item){
            ResourceLocation id = ResourceLocation.parse(item.prototype().ID);
            if (!BuiltInRegistries.ITEM.containsKey(id)){
                throw new IllegalArgumentException("物品未注册: " + id);
            }
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id), item.getCount());
            if (stack.isEmpty()) throw new IllegalArgumentException("不能加入空物品: " + id);
            return stack;
        }
    }
}
