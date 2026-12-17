package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.actor.Boundary;
import cn.jehorstudio.minetale.kernel.engine.actor.light.Light;
import cn.jehorstudio.minetale.kernel.engine.actor.property.Material;
import cn.jehorstudio.minetale.kernel.engine.play.TextureAtlas;
import cn.jehorstudio.minetale.kernel.engine.render.*;
import cn.jehorstudio.minetale.kernel.engine.render.data.RenderSnapshot.ActorState;
import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxModel;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxPose;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/** 按插值后的逻辑快照生成 std140/std430 数据。场景相同与否由实际打包结果决定。 */
public final class ScenePacker {
    public static final float FAR_CLIP = 1024f;
    static final int HEADER = 16;
    static final int BOX = 192;
    static final int MODEL = 32;
    static final int ACTOR = 112;
    static final int LIGHT = 64;

    public record CameraData(ByteBuffer bytes) {}
    public record GeometryData(ByteBuffer models, ByteBuffer boxes, int modelCount, int boxCount,
                               boolean allOpaque, boolean[] opaqueModels) {}
    public record ActorData(ByteBuffer bytes, int count, int instances) {}
    public record LightData(ByteBuffer bytes, int pointEnd, int areas) {
        /** 插值后最亮的颜色通道乘以强度，用于选择优先投影的灯。 */
        public float peakPower(int index) {
            int rgb = HEADER + index * LIGHT + 16;
            return Math.max(bytes.getFloat(rgb), Math.max(bytes.getFloat(rgb + 4), bytes.getFloat(rgb + 8)))
                    * bytes.getFloat(rgb + 12);
        }
    }
    public record FogData(float red, float green, float blue, float density, float anisotropy) {
        public boolean enabled() { return density > 0; }
    }
    public record DrawBatch(int firstActor, int actorCount, int boxCount, boolean opaque) {
        public int faces() { return Math.multiplyExact(Math.multiplyExact(actorCount, boxCount), 6); }
    }
    public record PackedScene(Extent extent, PlayAssets assets, CameraData camera, GeometryData geometry,
                              ActorData actors, LightData lights, FogData fog, List<DrawBatch> batches) {}

    private final float[] matrix = new float[16];

    private static void writeMatrix(ByteBuffer dst, float[] values) {
        for (float value : values) dst.putFloat(value);
    }

    private final Matrix4f actorTransform = new Matrix4f();
    private final Matrix4f view = new Matrix4f(), projection = new Matrix4f(), inverse = new Matrix4f();
    private final Matrix4d boxTransform = new Matrix4d();
    private TextureAtlas atlas;
    private Set<TextureAtlas.Region> opaque;
    private record Entry(BoxModel model, BoxPose pose) {}
    private List<Entry> packedModels;
    private GeometryData packed;

    public PackedScene pack(FrameInput input, PlayAssets assets) {
        // Actor 索引按完整实例 ID 升序分配，光栅和求交共用这一顺序
        var ordered = new ArrayList<>(input.current().actors().values());
        ordered.sort(Comparator.comparingLong(ActorState::id));
        var models = new LinkedHashMap<Entry, Integer>();
        int[] indices = new int[ordered.size()];
        int count = 0;
        var previous = input.previous();
        for (int i = 0; i < ordered.size(); ++i) {
            var to = ordered.get(i);
            var from = previous == null ? null : previous.actors().get(to.id());
            var model = from != null && to.interpolation()
                    ? to.geometry().interpolateFrom(from.geometry(), input.alpha()) : to.geometry().model();
            if (model.boxes().isEmpty()) continue;
            if (count != i) ordered.set(count, to);
            var pose = to.geometry().poseFrom(from != null && to.interpolation() ? from.geometry() : null, input.alpha());
            indices[count++] = models.computeIfAbsent(new Entry(model, pose), k -> models.size());
        }
        var geometry = geometry(List.copyOf(models.keySet()), assets);
        var actors = actors(input, ordered, indices, count);
        return new PackedScene(input.extent(), assets, camera(input), geometry, actors,
                lights(input), fog(input), batches(actors, geometry, indices));
    }

    private static ByteBuffer bytes(int header, int items, int stride) {
        return ByteBuffer.allocate(Math.addExact(header, Math.multiplyExact(items, stride)))
                .order(ByteOrder.nativeOrder()).position(header);
    }

    CameraData camera(FrameInput input) {
        var to = input.current().camera();
        var from = input.previous() == null || !to.interpolation() ? null : input.previous().camera();
        var p = to.position();
        var q = to.rotation().toQuaternion();
        double fov = to.fov();
        float alpha = input.alpha();
        if (from != null && alpha < 1) {
            p = from.position().lerp(p, alpha);
            q = from.rotation().toQuaternion().slerp(q, alpha);
            fov = mix(from.fov(), fov, alpha);
        }
        view.rotationX((float) (-Math.PI / 2)).rotate(new Quaternionf().set(q).conjugate())
                .translate(-(float) p.x(), -(float) p.y(), -(float) p.z());
        float aspect = (float) input.extent().width() / input.extent().height();
        boolean perspective = to.projection() == Projection.PERSPECTIVE;
        if (perspective) projection.setPerspective((float) Math.toRadians(fov), aspect, .24f, FAR_CLIP);
        else projection.setOrtho(-5f * aspect, 5f * aspect, -5f, 5f, .01f, FAR_CLIP);
        projection.mul(view, inverse).invert();
        var forward = q.transformUnitPositiveY(new Vector3d());
        var data = bytes(0, 1, 224);
        writeMatrix(data, view.get(matrix));
        writeMatrix(data, projection.get(matrix));
        writeMatrix(data, inverse.get(matrix));
        data.position(192).putFloat((float) p.x()).putFloat((float) p.y()).putFloat((float) p.z()).putFloat(1)
                .putFloat((float) forward.x).putFloat((float) forward.y).putFloat((float) forward.z).putFloat(perspective ? 1 : 0);
        return new CameraData(data.flip());
    }

    // 面光沿整个面投影，检查完整 UV 区间内的纹素。与点光的实心内区共用一份掩码。
    // 普通区间不含最大端点，极窄或常量 UV 还须覆盖浮点误差可能触及的相邻纹素。
    private boolean solidFace(BoxModel.FaceUV uv, TextureAtlas.Region region) {
        float ux = Math.max(Math.abs(uv.u0()), Math.abs(uv.u1()));
        float vy = Math.max(Math.abs(uv.v0()), Math.abs(uv.v1()));
        if (!(ux < 32 && vy < 32)) return false;
        double du = Math.max(0, 10 * Math.ulp(Math.max(1f, ux)) - Math.abs((double) uv.u1() - uv.u0()) / 1024);
        double dv = Math.max(0, 10 * Math.ulp(Math.max(1f, vy)) - Math.abs((double) uv.v1() - uv.v0()) / 1024);
        int x0 = (int) Math.floor((Math.min(uv.u0(), uv.u1()) - du) * region.width());
        int y0 = (int) Math.floor((Math.min(uv.v0(), uv.v1()) - dv) * region.height());
        double xmax = (Math.max(uv.u0(), uv.u1()) + du) * region.width();
        double ymax = (Math.max(uv.v0(), uv.v1()) + dv) * region.height();
        int x1 = (int) Math.floor(du > 0 ? xmax : Math.nextDown(xmax));
        int y1 = (int) Math.floor(dv > 0 ? ymax : Math.nextDown(ymax));
        // 超大 UV 区域保留着色器判定，限制动画模型重打包的 CPU 开销
        if ((long) (x1 - x0 + 1) * (y1 - y0 + 1) > 4096) return false;
        var image = atlas.base().albedo();
        for (int y = y0; y <= y1; ++y) {
            int row = image.getHeight() - 1 - region.y() - Math.floorMod(y, region.height());
            for (int x = x0; x <= x1; ++x) {
                if ((image.getRGB(region.x() + Math.floorMod(x, region.width()), row) >>> 24) < 128) return false;
            }
        }
        return true;
    }

    private GeometryData geometry(List<Entry> models, PlayAssets assets) {
        if (atlas != assets.atlas()) {
            atlas = assets.atlas();
            opaque = atlas.opaqueRegions();
            packedModels = null;
        }
        if (models.equals(packedModels)) return packed;
        if (packedModels != null && models.size() == packedModels.size()) {
            boolean sameLayout = true;
            for (int i = 0; i < models.size(); i++) {
                if (models.get(i).model != packedModels.get(i).model) {
                    sameLayout = false;
                    break;
                }
            }
            if (sameLayout) return updatePoses(models);
        }
        int count = 0;
        for (var entry : models) count = Math.addExact(count, entry.model.boxes().size());
        var modelData = bytes(HEADER, models.size(), MODEL);
        modelData.putInt(0, models.size());
        var boxes = bytes(0, count, BOX);
        boolean allOpaque = !models.isEmpty();
        var opaqueModels = new boolean[models.size()];
        for (int index = 0; index < models.size(); ++index) {
            var model = models.get(index).model;
            var region = atlas.region(model.material());
            boolean solid = opaque.contains(region);
            var pose = models.get(index).pose;
            if (pose == null) pose = new BoxPose(model);
            int first = boxes.position() / BOX;
            for (int i = 0; i < model.boxes().size(); ++i) {
                pose.boxTransform(i, boxTransform);
                var box = model.boxes().get(i);
                writeMatrix(boxes, boxTransform.get(matrix));
                var h = box.halfSize();
                boxes.putFloat((float) h.x()).putFloat((float) h.y()).putFloat((float) h.z()).putFloat(0);
                int mask = 0, opaqueFaces = 0;
                for (int face = 0; face < box.faces().size(); ++face) {
                    var uv = box.faces().get(face);
                    if (!uv.visible()) continue;
                    mask |= 1 << face;
                    if (solid || solidFace(uv, region)) opaqueFaces |= 1 << face;
                }
                boxes.putInt(mask).putInt(box.inverted() ? 1 : 0).putInt(opaqueFaces).putInt(0);
                for (var uv : box.faces()) boxes.putFloat(uv.u0()).putFloat(uv.v0()).putFloat(uv.u1()).putFloat(uv.v1());
            }
            allOpaque &= solid;
            opaqueModels[index] = solid;
            modelData.putInt(first).putInt(model.boxes().size()).putInt(solid ? 1 : 0).putInt(0)
                    .putInt(region.x()).putInt(region.y()).putInt(region.width()).putInt(region.height());
        }
        packedModels = models;
        packed = new GeometryData(modelData.flip(), boxes.flip(), models.size(), count, allOpaque, opaqueModels);
        return packed;
    }

    // 保留上一帧的缓冲区供变化检测使用
    private GeometryData updatePoses(List<Entry> models) {
        var boxes = bytes(0, packed.boxCount, BOX);
        boxes.put(packed.boxes.duplicate()).flip();
        int offset = 0;
        for (int i = 0; i < models.size(); i++) {
            var entry = models.get(i);
            int count = entry.model.boxes().size();
            if (entry.pose != packedModels.get(i).pose) {
                var pose = entry.pose != null ? entry.pose : new BoxPose(entry.model);
                for (int j = 0; j < count; j++) {
                    boxes.position(offset + j * BOX);
                    writeMatrix(boxes, pose.boxTransform(j, boxTransform).get(matrix));
                }
            }
            offset += count * BOX;
        }
        packedModels = models;
        packed = new GeometryData(packed.models, boxes.rewind(), packed.modelCount, packed.boxCount,
                packed.allOpaque, packed.opaqueModels);
        return packed;
    }

    private ActorData actors(FrameInput input, List<ActorState> ordered, int[] indices, int count) {
        var data = bytes(HEADER, count, ACTOR);
        int instances = 0;
        float alpha = input.alpha();
        for (int i = 0; i < count; ++i) {
            var to = ordered.get(i);
            int index = indices[i];
            var from = input.previous() == null || !to.interpolation() ? null : input.previous().actors().get(to.id());
            var p = to.position();
            var q = to.rotation().toQuaternion();
            var s = to.scale();
            var material = to.material();
            if (from != null && alpha < 1) {
                p = from.position().lerp(p, alpha);
                q = from.rotation().toQuaternion().slerp(q, alpha);
                s = from.scale().lerp(s, alpha);
                material = interpolateMaterial(from.material(), material, alpha);
            }
            actorTransform.translationRotateScale((float) p.x(), (float) p.y(), (float) p.z(),
                    (float) q.x, (float) q.y, (float) q.z, (float) q.w, (float) s.x(), (float) s.y(), (float) s.z());
            writeMatrix(data, actorTransform.get(matrix));
            if (material == null) {
                data.putFloat(1).putFloat(1).putFloat(1).putFloat(0).putFloat(1).putFloat(0).putFloat(0).putFloat(0);
            } else {
                var c = material.basecolor();
                data.putFloat((float) c.x()).putFloat((float) c.y()).putFloat((float) c.z()).putFloat(1)
                        .putFloat((float) material.roughness()).putFloat((float) material.metalness())
                        .putFloat((float) material.emission()).putFloat((float) material.transparency());
            }
            // Boundary.createSolid 的六块壁板围成一个封闭长方体
            var entry = packedModels.get(index);
            int boxCount = entry.model.boxes().size();
            boolean shell = boxCount == 6 && entry.pose == null && packed.opaqueModels[index]
                    && to.geometry() instanceof Boundary.GeneratedModel boundary
                    && boundary.appearanceType() == Boundary.AppearanceType.SOLID;
            data.putInt(index).putInt(instances).putInt(shell ? 1 : 0).putInt(0);
            instances = Math.addExact(instances, boxCount);
        }
        data.putInt(0, count);
        return new ActorData(data.flip(), count, instances);
    }

    private List<DrawBatch> batches(ActorData actors, GeometryData geometry, int[] indices) {
        var result = new ArrayList<DrawBatch>();
        for (int first = 0; first < actors.count; ) {
            int model = indices[first];
            int end = first + 1;
            while (end < actors.count && indices[end] == model) ++end;
            result.add(new DrawBatch(first, end - first, packedModels.get(model).model.boxes().size(), geometry.opaqueModels[model]));
            first = end;
        }
        return result;
    }

    LightData lights(FrameInput input) {
        var data = bytes(HEADER, input.current().lights().size(), LIGHT);
        int areas = 0;
        int count = 0;
        float alpha = input.alpha();
        // 先点光后面光，保留各类型内部的快照顺序
        var sources = input.current().lights().values();
        for (int kind = 0; kind < 2; ++kind) {
            boolean area = kind == 1;
            for (var to : sources) {
                if (area != (to.type() == Light.Type.AREA)) continue;
                var from = input.previous() == null ? null : input.previous().lights().get(to.id());
                var p = to.position();
                var q = to.rotation().toQuaternion();
                var c = to.color();
                double intensity = to.intensity(), radius = to.radius(), spread = to.spread();
                if (from != null && to.interpolation() && from.type() == to.type() && alpha < 1) {
                    p = from.position().lerp(p, alpha);
                    q = from.rotation().toQuaternion().slerp(q, alpha);
                    c = from.color().lerp(c, alpha);
                    intensity = mix(from.intensity(), intensity, alpha);
                    radius = mix(from.radius(), radius, alpha);
                    spread = mix(from.spread(), spread, alpha);
                }
                if (!((float) intensity > 0)) continue;
                if (area && (!((float) radius > 0) || !Float.isFinite((float) radius))) continue;
                // 发光方向的权重为 max(1 - tan²θ / tan²α, 0)。积分后保持总光通量
                // α 为半扩散角。极小角使用级数，避免大数相减
                double slope = 0, gain = 1, correction = 1;
                if (area) {
                    ++areas;
                    if (spread == 180) slope = 1e7;
                    else if (spread > 0.0001) {
                        double half = Math.toRadians(spread * 0.5);
                        double sin = Math.sin(half);
                        slope = Math.min(1e7, Math.tan(half));
                        double t = slope * slope;
                        double power = t < 1e-5 ? t * (0.5 - t / 3) : 1 - Math.log1p(t) / t;
                        gain = 1 / power;
                        // 中央完整圆盘的积分有解析解。补偿有限积分点在小扩散角的偏差
                        double a = 1 + 0.125 * t, b = 1 + 0.625 * t, c0 = 1 + 1.125 * t;
                        double sum = 1 / (a*a) + 2 / (b*b) + 1 / (c0*c0);
                        double estimate = (0.875/(a*a) + 0.75/(b*b)) / sum;
                        correction = Math.PI * power / (4 * sin * Math.atan(sin)) / estimate;
                    }
                }
                data.putFloat((float) p.x()).putFloat((float) p.y()).putFloat((float) p.z()).putFloat((float) radius)
                        .putFloat((float) c.x()).putFloat((float) c.y()).putFloat((float) c.z()).putFloat((float) intensity)
                        .putFloat((float) q.x()).putFloat((float) q.y()).putFloat((float) q.z()).putFloat((float) q.w())
                        .putInt(area ? 1 : 0).putFloat((float) slope).putFloat((float) gain).putFloat((float) correction);
                ++count;
            }
        }
        int pointEnd = count - areas;
        data.putInt(0, count).putInt(4, pointEnd);
        return new LightData(data.flip(), pointEnd, areas);
    }

    FogData fog(FrameInput input) {
        var to = input.current().fog();
        var from = input.previous() == null ? to : input.previous().fog();
        double t = input.alpha();
        float density = (float) mix(from.density(), to.density(), t);
        if (density == 0) return new FogData(0, 0, 0, 0, 0);
        return new FogData((float) mix(from.color().x(), to.color().x(), t),
                (float) mix(from.color().y(), to.color().y(), t),
                (float) mix(from.color().z(), to.color().z(), t), density,
                (float) mix(from.anisotropy(), to.anisotropy(), t));
    }

    private static double mix(double from, double to, double alpha) { return from * (1.0 - alpha) + to * alpha; }

    private static Material.Properties interpolateMaterial(Material.Properties from, Material.Properties to, double alpha) {
        if (alpha >= 1) return to;
        if (alpha <= 0) return from;
        if (from == null || to == null || from.blendMode() != to.blendMode() || from.equals(to)) return to;
        return new Material.Properties(to.blendMode(), new Vector3d(from.basecolor()).lerp(to.basecolor(), alpha),
                mix(from.roughness(), to.roughness(), alpha), mix(from.metalness(), to.metalness(), alpha),
                mix(from.emission(), to.emission(), alpha), mix(from.transparency(), to.transparency(), alpha));
    }
}
