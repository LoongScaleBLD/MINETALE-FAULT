package cn.jehorstudio.minetale.kernel.lib.resource.geometry;

import cn.jehorstudio.minetale.kernel.engine.play.MaterialLoader;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.lib.resource.load.Material;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class GeometryLoader {
    private static final String BASE = "/assets/model/geckolib/";

    private GeometryLoader() {}

    private static final Map<Model.Geckolib, BoxModel> CACHE =
            new ConcurrentHashMap<>();

    public static BoxModel loadCached(Model.Geckolib model) {
        return CACHE.computeIfAbsent(
                model,
                key -> {
                    try {
                        return load(key);
                    } catch (IOException error) {
                        throw new UncheckedIOException(error);
                    }
                }
        );
    }

    public static BoxModel load(
            Model.Geckolib model
    ) throws IOException {

        String id = model.getModelID();

        String path = id.substring(id.indexOf(':') + 1);

        String prefix = BASE + path + "/"
                + path.substring(path.lastIndexOf('/') + 1);

        try (
                var geometry = GeometryLoader.class
                        .getResourceAsStream(prefix + ".geo.json");

                var albedo = GeometryLoader.class
                        .getResourceAsStream(prefix + ".png");

                var normal = GeometryLoader.class
                        .getResourceAsStream(prefix + "_n.png");

                var pbr = GeometryLoader.class
                        .getResourceAsStream(prefix + "_s.png")
        ) {

            if (geometry == null) {
                throw new IOException("缺少几何文件");
            }

            Material material = MaterialLoader.loadLabPBR(
                    albedo, normal, pbr
            );

            return loadGeometry(geometry, material);

        } catch (IOException e) {
            throw new IOException(
                    "加载模型 " + id + " 失败：" + e.getMessage(),
                    e
            );
        }
    }

    public static BoxModel load(
            InputStream geometry,
            InputStream texture
    ) throws IOException {
        return loadGeometry(
                geometry,
                MaterialLoader.loadLabPBR(
                        texture, null, null
                )
        );
    }

    private static BoxModel loadGeometry(
            InputStream geometry,
            Material material
    ) throws IOException {
        String id = "外部模型";
        try {
            var root = new JsonReader().parse(new String(geometry.readAllBytes(), StandardCharsets.UTF_8));
            if (!"1.12.0".equals(string(root, "format_version"))) throw invalid(root, "仅支持几何格式 1.12.0");
            var definitions = array(root, "minecraft:geometry");
            if (definitions.size != 1) throw invalid(definitions, "每次必须恰好加载一个几何定义");
            var definition = definitions.child;
            var description = required(definition, "description");
            id = string(description, "identifier");
            var bones = readBones(definition);
            var boxes = readBoxes(definition, bones, dimension(description, "texture_width"),
                    dimension(description, "texture_height"));
            return new BoxModel(id, bones, boxes, material);
        } catch (RuntimeException e) {
            throw new IOException("无法解析几何资产 " + id + "：" + e.getMessage(), e);
        }
    }

    private static final Map<Model.Geckolib, java.util.Optional<BoxModel>> COLLISIONS = new ConcurrentHashMap<>();

    public static BoxModel collisionCached(Model.Geckolib model) {
        return COLLISIONS.computeIfAbsent(model, key -> {
            try {
                return java.util.Optional.ofNullable(loadCollision(key));
            } catch (IOException e) {
                throw new UncheckedIOException(key.getModelID(), e);
            }
        }).orElse(null);
    }

    public static BoxModel loadCollision(
            Model.Geckolib model
    ) throws IOException {

        String id = model.getModelID();

        String path = id.substring(
                id.indexOf(':') + 1
        );

        String resource = BASE + path
                + "/collision.geo.json";

        try (var geometry =
                     GeometryLoader.class.getResourceAsStream(resource)) {

            if (geometry == null) return null;

            return loadGeometry(geometry, null);
        }
    }

    private static List<BoxModel.Bone> readBones(JsonValue geometry) {
        var nodes = new LinkedHashMap<String, JsonValue>();
        if (geometry.has("bones")) {
            for (var node : array(geometry, "bones")) {
                String name = string(node, "name");
                if (nodes.put(name, node) != null) throw invalid(node, "重复骨骼：" + name);
                if (node.has("poly_mesh") || node.has("texture_meshes") || node.has("bind_pose_rotation")
                        || node.has("binding") || node.has("scale") || flag(node, "neverRender")) {
                    throw invalid(node, "骨骼包含不支持的几何或姿态属性：" + name);
                }
            }
        }
        var bones = new ArrayList<BoxModel.Bone>();
        var indices = new HashMap<String, Integer>();
        for (String name : nodes.keySet()) {
            var chain = new ArrayList<String>();
            var visiting = new HashSet<String>();
            String current = name;
            while (current != null && !indices.containsKey(current)) {
                if (!visiting.add(current)) throw invalid(nodes.get(current), "骨骼循环引用：" + current);
                var node = nodes.get(current);
                if (node == null) throw invalid(nodes.get(name), "找不到父骨骼：" + current);
                chain.add(current);
                current = node.has("parent") ? string(node, "parent") : null;
            }
            for (int i = chain.size() - 1; i >= 0; i--) {
                var node = nodes.get(chain.get(i));
                var offset = pivot(node);
                int parent = -1;
                if (current != null) {
                    offset.sub(pivot(nodes.get(current)));
                    parent = indices.get(current);
                }
                current = chain.get(i);
                indices.put(current, bones.size());
                bones.add(BoxModel.Bone.bedrock(current, parent, offset,
                        node.has("rotation") ? vector(node, "rotation") : new Vector3d(), new Vector3d(1)));
            }
        }
        return bones;
    }

    private static List<BoxModel.Box> readBoxes(JsonValue geometry, List<BoxModel.Bone> bones,
                                                int textureWidth, int textureHeight) {
        var boxes = new ArrayList<BoxModel.Box>();
        if (!geometry.has("bones")) return boxes;
        Map<String, Integer> indices = new HashMap<>();
        for (int i = 0; i < bones.size(); i++) indices.put(bones.get(i).name(), i);
        for (var node : geometry.get("bones")) {
            if (!node.has("cubes")) continue;
            String name = string(node, "name");
            var bonePivot = pivot(node);
            for (var cube : array(node, "cubes")) {
                try {
                    if (cube.has("scale") || cube.has("poly_mesh")) throw invalid(cube, "不支持此几何变换或网格");
                    var size = vector(cube, "size");
                    var center = toDT(vector(cube, "origin").fma(0.5, size));
                    var pivot = cube.has("pivot") ? pivot(cube) : new Vector3d(center);
                    var rotation = rotation(cube);
                    center.sub(pivot).rotate(rotation).add(pivot).sub(bonePivot);

                    double inflate = cube.has("inflate") ? number(cube.get("inflate"))
                            : node.has("inflate") ? number(node.get("inflate")) : 0;
                    var effective = new Vector3d(extent(size.x, inflate), extent(size.z, inflate),
                            extent(size.y, inflate));
                    if (!effective.isFinite() || !center.isFinite()) throw invalid(cube, "几何坐标超出有效范围");
                    if ((effective.x == 0 ? 1 : 0) + (effective.y == 0 ? 1 : 0)
                            + (effective.z == 0 ? 1 : 0) > 1) throw invalid(cube, "不支持线段或点");
                    boolean mirror = cube.has("mirror") ? flag(cube, "mirror") : flag(node, "mirror");
                    var faces = readUV(cube, size, textureWidth, textureHeight, mirror);
                    faces = mapFaces(faces, effective);
                    boolean inverted = (effective.x < 0) ^ (effective.y < 0) ^ (effective.z < 0);
                    boxes.add(new BoxModel.Box(indices.get(name), center, effective.absolute().div(32),
                            rotation, inverted, faces));
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException("骨骼 " + name + " 的 " + cube.trace() + "：" + e.getMessage(), e);
                }
            }
        }
        return boxes;
    }

    private static double extent(double size, double inflate) {
        return size < 0 ? size - 2 * inflate : size + 2 * inflate;
    }

    // Bedrock 文件先转换到 Blockbench 模型空间，再将上方转到 DT 的 +Z、前方转到 +Y。
    private static Vector3d toDT(Vector3d v) {
        return v.set(-v.x, -v.z, v.y).div(16);
    }

    private static Vector3d pivot(JsonValue node) {
        return node.has("pivot") ? toDT(vector(node, "pivot")) : new Vector3d();
    }

    private static Quaterniond rotation(JsonValue node) {
        if (!node.has("rotation")) return new Quaterniond();
        var r = vector(node, "rotation");
        return new Quaterniond().rotateY(Math.toRadians(-r.z)).rotateZ(Math.toRadians(-r.y))
                .rotateX(Math.toRadians(-r.x));
    }

    private static List<BoxModel.FaceUV> readUV(JsonValue cube, Vector3dc size, int textureWidth,
                                               int textureHeight, boolean mirror) {
        var uv = required(cube, "uv");
        double x = Math.abs(size.x()), y = Math.abs(size.y()), z = Math.abs(size.z());
        if (uv.isArray()) {
            // 展开图按原始边长占用的整纹素数排列，膨胀只影响几何。
            x = Math.floor(x);
            y = Math.floor(y);
            z = Math.floor(z);
        }
        String[] names = {"east", "west", "north", "south", "up", "down"};
        double[] widths = {z, z, x, x, x, x};
        double[] heights = {y, y, y, y, z, z};
        double[] left = {0, z + x, z, 2 * z + x, z + x, z + 2 * x};
        double[] top = {z, z, z, z, z, 0};
        if (uv.isArray()) tuple(uv, 2);
        else if (!uv.isObject()) throw invalid(uv, "需要展开坐标或逐面纹理对象");
        var faces = new ArrayList<BoxModel.FaceUV>(6);
        for (int i = 0; i < 6; i++) {
            int face = mirror && i < 2 ? i ^ 1 : i;
            double u, v, w = widths[face], h = heights[face];
            if (uv.isArray()) {
                u = number(uv.get(0)) + left[face];
                v = number(uv.get(1)) + top[face];
                if (face >= 4) w = -w;
                if (face == 4) h = -h;
            } else {
                var entry = uv.get(names[face]);
                if (entry == null) {
                    faces.add(new BoxModel.FaceUV(false, 0, 0, 0, 0));
                    continue;
                }
                if (entry.has("uv_rotation") || entry.has("material_instance")) {
                    throw invalid(entry, "不支持独立纹理旋转或面材质");
                }
                var start = tuple(required(entry, "uv"), 2);
                u = number(start.get(0));
                v = number(start.get(1));
                if (entry.has("uv_size")) {
                    var span = tuple(entry.get("uv_size"), 2);
                    w = number(span.get(0));
                    h = number(span.get(1));
                }
                if (face >= 4) {
                    u += w;
                    v += h;
                    w = -w;
                    h = -h;
                }
            }
            double end = u + w;
            faces.add(new BoxModel.FaceUV(true, (float)((mirror ? end : u) / textureWidth),
                    (float)(1 - v / textureHeight), (float)((mirror ? u : end) / textureWidth),
                    (float)(1 - (v + h) / textureHeight)));
        }
        return faces;
    }

    // 反射后先找到实际几何面，再按该面的固定插值轴调整端点。
    private static List<BoxModel.FaceUV> mapFaces(List<BoxModel.FaceUV> source, Vector3dc size) {
        var result = new ArrayList<BoxModel.FaceUV>(6);
        for (int i = 0; i < 6; i++) {
            int axis = i / 2;
            int uAxis = axis == 0 ? 1 : 0;
            int vAxis = axis == 2 ? 1 : 2;
            boolean swapped = size.get(axis) < 0;
            var uv = source.get(swapped ? i ^ 1 : i);
            boolean flipU = (size.get(uAxis) < 0) ^ (swapped && axis != 2);
            boolean flipV = (size.get(vAxis) < 0) ^ (swapped && axis == 2);
            result.add(new BoxModel.FaceUV(uv.visible() && size.get(uAxis) != 0 && size.get(vAxis) != 0,
                    flipU ? uv.u1() : uv.u0(), flipV ? uv.v1() : uv.v0(),
                    flipU ? uv.u0() : uv.u1(), flipV ? uv.v0() : uv.v1()));
        }
        return result;
    }

    private static Vector3d vector(JsonValue node, String key) {
        var v = tuple(required(node, key), 3);
        return new Vector3d(number(v.get(0)), number(v.get(1)), number(v.get(2)));
    }

    private static JsonValue tuple(JsonValue value, int size) {
        if (!value.isArray() || value.size != size) throw invalid(value, "需要 " + size + " 个分量");
        return value;
    }

    private static JsonValue array(JsonValue node, String key) {
        var value = required(node, key);
        if (!value.isArray()) throw invalid(value, "需要数组");
        return value;
    }

    private static double number(JsonValue value) {
        if (!value.isNumber() || !Double.isFinite(value.asDouble())) throw invalid(value, "需要有限数值");
        return value.asDouble();
    }

    private static int dimension(JsonValue node, String key) {
        double value = number(required(node, key));
        if (value <= 0 || value != (int)value) throw invalid(node, "无效的贴图尺寸：" + key);
        return (int)value;
    }

    private static String string(JsonValue node, String key) {
        var value = required(node, key);
        if (!value.isString() || value.asString().isBlank()) throw invalid(value, "需要非空名称：" + key);
        return value.asString();
    }

    private static boolean flag(JsonValue node, String key) {
        var value = node.get(key);
        if (value == null) return false;
        if (!value.isBoolean()) throw invalid(value, "需要布尔值");
        return value.asBoolean();
    }

    private static IllegalArgumentException invalid(JsonValue value, String message) {
        return new IllegalArgumentException(value.trace() + "：" + message);
    }

    private static JsonValue required(JsonValue node, String key) {
        var value = node.get(key);
        if (value == null) throw invalid(node, "缺少必要字段：" + key);
        return value;
    }
}
