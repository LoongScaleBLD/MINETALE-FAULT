package cn.jehorstudio.minetale.lib.entity;

import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.lib.model.obj.ObjModelAdapter;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Map;
import java.util.WeakHashMap;

/** 由原版实体调度调用，在实体局部坐标绘制 Kernel 指定的模型。 */
@EventBusSubscriber(modid = MineTale.modid, value = Dist.CLIENT)
public final class ProxyEntityRender extends EntityRenderer<MinecraftProxyEntity> {
    // 以烘焙实例为键，资源重载后旧模型和对应范围可被回收。
    private final Map<BakedModel, Double> modelRadii = new WeakHashMap<>();

    public ProxyEntityRender(EntityRendererProvider.Context context) {
        super(context);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ProxyEntityRegistry.PROXY.get(), ProxyEntityRender::new);
    }

    @Override
    public void render(MinecraftProxyEntity entity, float yaw, float partialTick,
                       PoseStack poses, MultiBufferSource buffers, int packedLight) {
        if (!entity.getObjModelId().isEmpty() && !entity.isInvisible()) {
            BakedModel model = ObjModelAdapter.getModel(entity.getObjModelId());

            //RenderType type = entity.isEmissive()
            //? RenderType.eyes(InventoryMenu.BLOCK_ATLAS)
            //: RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
            /*RenderType.eyes不写入深度，可能会导致遮挡问题*/
            RenderType type=RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);

            poses.pushPose();
            poses.mulPose(entity.getRenderRotation(partialTick));
            var scale = entity.getRenderScale(partialTick);
            poses.scale(scale.x, scale.y, scale.z);
            var color = entity.getColorOverride();
            var consumer = buffers.getBuffer(type);
            int light = entity.isEmissive() ? LightTexture.FULL_BRIGHT : packedLight;
            RandomSource random = RandomSource.create(42);
            // 为所有面应用颜色，包括没有 tint index 的 OBJ 面。
            for (int face = 0; face <= Direction.values().length; face++) {
                Direction direction = face == Direction.values().length ? null : Direction.values()[face];
                random.setSeed(42);
                for (var quad : model.getQuads(null, direction, random, ModelData.EMPTY, null)) {
                    consumer.putBulkData(poses.last(), quad, color.x(), color.y(), color.z(), 1.0f,
                            light, OverlayTexture.NO_OVERLAY);
                }
            }
            poses.popPose();
        }
        super.render(entity, yaw, partialTick, poses, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(MinecraftProxyEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    @Override
    public boolean shouldRender(MinecraftProxyEntity entity, Frustum frustum, double x, double y, double z) {
        if (entity.getObjModelId().isEmpty() || !entity.shouldRender(x, y, z)) {
            return false;
        }
        if (entity.noCulling) return true;
        var previous = entity.getRenderScale(0);
        var current = entity.getRenderScale(1);
        double scale = Math.max(Math.max(Math.abs(previous.x), Math.abs(previous.y)), Math.abs(previous.z));
        scale = Math.max(scale, Math.max(Math.max(Math.abs(current.x), Math.abs(current.y)), Math.abs(current.z)));
        double radius = modelRadii.computeIfAbsent(ObjModelAdapter.getModel(entity.getObjModelId()), ProxyEntityRender::modelRadius) * scale;
        // 包含前后 tick 的位置和任意旋转，裁剪不依赖代理实体的碰撞尺寸。
        AABB bounds = new AABB(Math.min(entity.xOld, entity.getX()), Math.min(entity.yOld, entity.getY()), Math.min(entity.zOld, entity.getZ()),
                Math.max(entity.xOld, entity.getX()), Math.max(entity.yOld, entity.getY()), Math.max(entity.zOld, entity.getZ()));
        return frustum.isVisible(bounds.inflate(radius + 0.5));
    }

    private static double modelRadius(BakedModel model) {
        double squaredRadius = 0;
        RandomSource random = RandomSource.create(42);
        for (int face = 0; face <= Direction.values().length; face++) {
            Direction direction = face == Direction.values().length ? null : Direction.values()[face];
            random.setSeed(42);
            for (var quad : model.getQuads(null, direction, random, ModelData.EMPTY, null)) {
                int[] vertices = quad.getVertices();
                int stride = vertices.length / 4;
                for (int vertex = 0; vertex < 4; vertex++) {
                    int offset = vertex * stride;
                    double x = Float.intBitsToFloat(vertices[offset]);
                    double y = Float.intBitsToFloat(vertices[offset + 1]);
                    double z = Float.intBitsToFloat(vertices[offset + 2]);
                    squaredRadius = Math.max(squaredRadius, x * x + y * y + z * z);
                }
            }
        }
        return Math.sqrt(squaredRadius);
    }
}
