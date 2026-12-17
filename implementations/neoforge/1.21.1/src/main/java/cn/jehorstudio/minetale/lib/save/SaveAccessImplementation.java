package cn.jehorstudio.minetale.lib.save;

import cn.jehorstudio.minetale.kernel.lib.save.DataSlot;
import cn.jehorstudio.minetale.kernel.lib.save.SaveAccess;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

public class SaveAccessImplementation implements SaveAccess {
    private static final SavedData.Factory<Store> FACTORY =
            new SavedData.Factory<>(Store::new, Store::load);

    private final MinecraftServer server;

    public SaveAccessImplementation(MinecraftServer server){
        this.server=server;
    }

    private Store store(DataSlot slot){
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, slot.fileName());
    }

    @Override
    public Set<String> keys(DataSlot slot, String prefix) {
        Set<String> result = new HashSet<>();
        for (String key : store(slot).values.getAllKeys()) {
            if (key.startsWith(prefix)) result.add(key);
        }
        return result;
    }

    @Override
    public void remove(DataSlot slot, String key) {
        Store data = store(slot);
        if (data.values.contains(key)) {
            data.values.remove(key);
            data.setDirty();
        }
    }

    @Override
    public int readInt(DataSlot slot, String key, int DEFAULT) {
        CompoundTag tag= store(slot).values;
        return tag.contains(key, CompoundTag.TAG_INT) ? tag.getInt(key) : DEFAULT;
    }

    @Override
    public long readLong(DataSlot slot, String key, long DEFAULT) {
        CompoundTag tag = store(slot).values;
        return tag.contains(key, Tag.TAG_LONG) ? tag.getLong(key) : DEFAULT;
    }

    @Override
    public double readDouble(DataSlot slot, String key, double DEFAULT) {
        CompoundTag tag = store(slot).values;
        return tag.contains(key, Tag.TAG_DOUBLE) ? tag.getDouble(key) : DEFAULT;
    }

    @Override
    public String readString(DataSlot slot, String key, String DEFAULT) {
        CompoundTag tag = store(slot).values;
        return tag.contains(key, Tag.TAG_STRING) ? tag.getString(key) : DEFAULT;
    }

    @Override
    public void writeInt(DataSlot slot, String key, int value) {
        Store data = store(slot);
        data.values.putInt(key, value);
        data.setDirty();
    }

    @Override
    public void writeLong(DataSlot slot, String key, long value) {
        Store data = store(slot);
        data.values.putLong(key, value);
        data.setDirty();
    }

    @Override
    public void writeDouble(DataSlot slot, String key, double value) {
        Store data = store(slot);
        data.values.putDouble(key, value);
        data.setDirty();
    }

    @Override
    public void writeString(DataSlot slot, String key, String value) {
        Store data = store(slot);
        data.values.putString(key, value);
        data.setDirty();
    }

    private static final class Store extends SavedData{
        private final CompoundTag values;

        private Store(){
            this(new CompoundTag());
        }

        private Store(CompoundTag values){
            this.values=values;
        }

        private static Store load(CompoundTag tag,
                                  HolderLookup.Provider registries){
            return new Store(tag.getCompound("values"));
        }

        @Override
        public CompoundTag save(
                CompoundTag tag,
                HolderLookup.Provider registries
        ){
            tag.put("values", values.copy());
            return tag;
        }
    }
}
