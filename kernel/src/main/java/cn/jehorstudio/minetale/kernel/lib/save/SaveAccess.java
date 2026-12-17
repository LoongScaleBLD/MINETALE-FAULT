package cn.jehorstudio.minetale.kernel.lib.save;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.Set;

/**
 * 从Implementation存档读写Java基础类型数据
 * */
@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
public interface SaveAccess {
    Set<String> keys(DataSlot slot, String prefix);
    void remove(DataSlot slot, String key);

    int readInt(DataSlot slot, String key, int DEFAULT);
    long readLong(DataSlot slot, String key, long DEFAULT);
    double readDouble(DataSlot slot, String key, double DEFAULT);
    String readString(DataSlot slot, String key, String DEFAULT);

    void writeInt(DataSlot slot, String key, int value);
    void writeLong(DataSlot slot, String key, long value);
    void writeDouble(DataSlot slot, String key, double value);
    void writeString(DataSlot slot, String key, String value);

    default Vector3d readVector3d(DataSlot slot, String key, Vector3dc DEFAULT) {
        return new Vector3d(
                readDouble(slot, key + ".x", DEFAULT.x()),
                readDouble(slot, key + ".y", DEFAULT.y()),
                readDouble(slot, key + ".z", DEFAULT.z()));
    }

    default void writeVector3d(DataSlot slot, String key, Vector3dc value) {
        writeDouble(slot, key + ".x", value.x());
        writeDouble(slot, key + ".y", value.y());
        writeDouble(slot, key + ".z", value.z());
    }

    default Quaterniond readQuaterniond(DataSlot slot, String key, Quaterniondc DEFAULT) {
        return new Quaterniond(
                readDouble(slot, key + ".x", DEFAULT.x()),
                readDouble(slot, key + ".y", DEFAULT.y()),
                readDouble(slot, key + ".z", DEFAULT.z()),
                readDouble(slot, key + ".w", DEFAULT.w()));
    }

    default void writeQuaterniond(DataSlot slot, String key, Quaterniondc value) {
        writeDouble(slot, key + ".x", value.x());
        writeDouble(slot, key + ".y", value.y());
        writeDouble(slot, key + ".z", value.z());
        writeDouble(slot, key + ".w", value.w());
    }
}
