package cn.jehorstudio.minetale.lib.entity;

import cn.jehorstudio.minetale.kernel.lib.entity.EntityInitialSnapshot;
import cn.jehorstudio.minetale.kernel.lib.entity.render.EntityStateSnapshot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 服务端承载 Kernel 快照；客户端仅对同步结果进行显示插值。 */
public class MinecraftProxyEntity extends Entity {
    private static final EntityDataAccessor<String> OBJ_MODEL = SynchedEntityData.defineId(MinecraftProxyEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> GECKO_MODEL = SynchedEntityData.defineId(MinecraftProxyEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> ANIMATABLE = SynchedEntityData.defineId(MinecraftProxyEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EMISSIVE = SynchedEntityData.defineId(MinecraftProxyEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Quaternionf> ROTATION = SynchedEntityData.defineId(MinecraftProxyEntity.class, EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Vector3f> SCALE = SynchedEntityData.defineId(MinecraftProxyEntity.class, EntityDataSerializers.VECTOR3);

    private static final EntityDataAccessor<Vector3f> COLOR_OVERRIDE = SynchedEntityData.defineId(MinecraftProxyEntity.class, EntityDataSerializers.VECTOR3);

    private final Quaternionf previousRotation = new Quaternionf();
    private final Quaternionf renderRotation = new Quaternionf();
    private final Vector3f previousScale = new Vector3f(1);
    private final Vector3f renderScale = new Vector3f(1);
    private boolean appearanceInitialized;
    private boolean receivedInitialData;
    private int lerpSteps;
    private double targetX, targetY, targetZ;
    private float targetYaw, targetPitch;

    public MinecraftProxyEntity(EntityType<? extends MinecraftProxyEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OBJ_MODEL, "");
        builder.define(GECKO_MODEL, "");
        builder.define(ANIMATABLE, false);
        builder.define(EMISSIVE, false);
        builder.define(ROTATION, new Quaternionf());
        builder.define(SCALE, new Vector3f(1));
        builder.define(COLOR_OVERRIDE, new Vector3f(1));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    public void initialize(EntityInitialSnapshot init) {
        entityData.set(OBJ_MODEL, init.objModel() == null ? "" : init.objModel().getModelID());
        entityData.set(GECKO_MODEL, init.geckoModel() == null ? "" : init.geckoModel().getModelID());
        entityData.set(ANIMATABLE, init.animatable());
        entityData.set(EMISSIVE, init.glowing());
        entityData.set(COLOR_OVERRIDE, init.colorOverride() == null ? new Vector3f(1) : new Vector3f(init.colorOverride()));
        applyState(init.startState());
    }

    public void applyState(EntityStateSnapshot snapshot) {
        var position = snapshot.position();
        setPos(position.x(), position.y(), position.z());
        // 使用新对象，使 SynchedEntityData 能识别变化并发送脏数据。
        entityData.set(ROTATION, new Quaternionf(snapshot.rotation()));
        entityData.set(SCALE, new Vector3f().set(snapshot.scale()));
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        targetX = x;
        targetY = y;
        targetZ = z;
        targetYaw = yaw;
        targetPitch = pitch;
        lerpSteps = Math.max(0, steps);
        if (lerpSteps == 0) {
            super.lerpTo(x, y, z, yaw, pitch, steps);
        }
    }

    @Override
    public double lerpTargetX() { return lerpSteps > 0 ? targetX : getX(); }
    @Override
    public double lerpTargetY() { return lerpSteps > 0 ? targetY : getY(); }
    @Override
    public double lerpTargetZ() { return lerpSteps > 0 ? targetZ : getZ(); }
    @Override
    public float lerpTargetYRot() { return lerpSteps > 0 ? targetYaw : getYRot(); }
    @Override
    public float lerpTargetXRot() { return lerpSteps > 0 ? targetPitch : getXRot(); }

    @Override
    public void onSyncedDataUpdated(java.util.List<SynchedEntityData.DataValue<?>> values) {
        super.onSyncedDataUpdated(values);
        if (!receivedInitialData) {
            receivedInitialData = true;
            appearanceInitialized = false;
            initializeAppearance();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (lerpSteps > 0) {
                lerpPositionAndRotationStep(lerpSteps--, targetX, targetY, targetZ, targetYaw, targetPitch);
            }
            initializeAppearance();
            previousRotation.set(renderRotation);
            previousScale.set(renderScale);
            renderRotation.set(entityData.get(ROTATION));
            renderScale.set(entityData.get(SCALE));
        }
    }

    private void initializeAppearance() {
        if (!appearanceInitialized) {
            previousRotation.set(entityData.get(ROTATION));
            renderRotation.set(previousRotation);
            previousScale.set(entityData.get(SCALE));
            renderScale.set(previousScale);
            appearanceInitialized = true;
        }
    }

    public String getObjModelId() { return entityData.get(OBJ_MODEL); }
    public String getGeckoModelId() { return entityData.get(GECKO_MODEL); }
    public boolean isAnimatable() { return entityData.get(ANIMATABLE); }
    public boolean isEmissive() { return entityData.get(EMISSIVE); }
    public org.joml.Vector3fc getColorOverride() { return entityData.get(COLOR_OVERRIDE); }

    public Quaternionf getRenderRotation(float partialTick) {
        initializeAppearance();
        return previousRotation.slerp(renderRotation, partialTick, new Quaternionf());
    }

    public Vector3f getRenderScale(float partialTick) {
        initializeAppearance();
        return previousScale.lerp(renderScale, partialTick, new Vector3f());
    }
}
