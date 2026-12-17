package cn.jehorstudio.minetale.kernel.lib.entity;

import cn.jehorstudio.minetale.kernel.LogMineTale;
import cn.jehorstudio.minetale.kernel.lib.entity.render.EntityStateSnapshot;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.lib.save.SaveAccess;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.UUID;

import static cn.jehorstudio.minetale.kernel.lib.save.DataSlot.PROXY_ENTITY;

public final class ProxyEntityInitial {
    private final SaveAccess save;

    public ProxyEntityInitial(SaveAccess save) {
        this.save = save;
    }

    @FunctionalInterface
    public interface Restore {
        boolean spawn(UUID id, String dimension, EntityInitialSnapshot snapshot);
    }

    public void restore(Restore restore) {
        for (String key : save.keys(PROXY_ENTITY, "entity.")) {
            if (!key.endsWith(".dimension")) continue;
            String prefix = key.substring(0, key.length() - "dimension".length());
            try {
                UUID id = UUID.fromString(prefix.substring("entity.".length(), prefix.length() - 1));
                String obj = save.readString(PROXY_ENTITY, prefix + "obj", "");
                String gecko = save.readString(PROXY_ENTITY, prefix + "gecko", "");
                var color = save.readInt(PROXY_ENTITY, prefix + "hasColor", 0) == 0 ? null
                        : new Vector3f().set(save.readVector3d(PROXY_ENTITY, prefix + "color", new Vector3d(1)));
                var state = new EntityStateSnapshot(
                        save.readVector3d(PROXY_ENTITY, prefix + "position", new Vector3d()),
                        save.readQuaterniond(PROXY_ENTITY, prefix + "rotation", new Quaterniond()),
                        save.readVector3d(PROXY_ENTITY, prefix + "scale", new Vector3d(1)));
                var snapshot = new EntityInitialSnapshot(state,
                        obj.isEmpty() ? null : Model.ObjModel.valueOf(obj),
                        gecko.isEmpty() ? null : Model.Geckolib.valueOf(gecko),
                        save.readInt(PROXY_ENTITY, prefix + "animatable", 0) != 0,
                        save.readInt(PROXY_ENTITY, prefix + "glowing", 0) != 0, color);
                String dimension = save.readString(PROXY_ENTITY, key, "");
                if (!restore.spawn(id, dimension, snapshot)) {
                    LogMineTale.LOGGER.warn("没能成功在维度 {} 恢复代理实体 {}", dimension, id);
                }
            } catch (IllegalArgumentException e) {
                LogMineTale.LOGGER.warn("代理实体存档字段无效: " + key, e);
            }
        }
    }

    private static String prefix(UUID id) {
        return "entity." + id + ".";
    }

    public void created(UUID id, UUID creator, String dimension, EntityInitialSnapshot init) {
        String prefix = prefix(id);
        save.writeString(PROXY_ENTITY, prefix + "creator", creator.toString());
        save.writeString(PROXY_ENTITY, prefix + "obj", init.objModel() == null ? "" : init.objModel().name());
        save.writeString(PROXY_ENTITY, prefix + "gecko", init.geckoModel() == null ? "" : init.geckoModel().name());
        save.writeInt(PROXY_ENTITY, prefix + "animatable", init.animatable() ? 1 : 0);
        save.writeInt(PROXY_ENTITY, prefix + "glowing", init.glowing() ? 1 : 0);
        save.writeInt(PROXY_ENTITY, prefix + "hasColor", init.colorOverride() == null ? 0 : 1);
        if (init.colorOverride() != null) {
            save.writeVector3d(PROXY_ENTITY, prefix + "color", new Vector3d(init.colorOverride()));
        }
        transform(id, init.startState());
        save.writeString(PROXY_ENTITY, prefix + "dimension", dimension);
    }

    public void transform(UUID id, EntityStateSnapshot state) {
        String prefix = prefix(id);
        save.writeVector3d(PROXY_ENTITY, prefix + "position", state.position());
        save.writeQuaterniond(PROXY_ENTITY, prefix + "rotation", state.rotation());
        save.writeVector3d(PROXY_ENTITY, prefix + "scale", state.scale());
    }

    public boolean remove(UUID id) {
        var keys = save.keys(PROXY_ENTITY, prefix(id));
        for (String key : keys) save.remove(PROXY_ENTITY, key);
        return !keys.isEmpty();
    }
}
