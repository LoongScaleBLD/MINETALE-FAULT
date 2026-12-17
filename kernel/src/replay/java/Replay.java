import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.engine.actor.*;
import cn.jehorstudio.minetale.kernel.engine.actor.light.Light;
import cn.jehorstudio.minetale.kernel.engine.act.translation.Vectors.Vec3;
import cn.jehorstudio.minetale.kernel.engine.play.*;
import cn.jehorstudio.minetale.kernel.engine.render.*;
import cn.jehorstudio.minetale.kernel.engine.render.data.RenderSnapshot;
import cn.jehorstudio.minetale.kernel.engine.render.display.DisplayTarget.DeviceId;
import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;
import cn.jehorstudio.minetale.kernel.engine.render.vk.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.FrameDiagnostics.FrameReport;
import cn.jehorstudio.minetale.kernel.lib.key.InputStateAccess;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxModel;
import cn.jehorstudio.minetale.kernel.lib.resource.load.Material;
import cn.jehorstudio.minetale.kernel.runtime.*;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

public final class Replay {
    static final int frames = Integer.getInteger("frames", 120);
    record ReplayCase(String name, TextureAtlas atlas, List<RenderSnapshot> snaps) {}
    record MeasurementOptions(Extent extent, int warmup, int frames, float alpha, Set<String> points) {}
    record ReplayResult(double wallMs, List<FrameReport> reports, Map<String, byte[]> captures, long peak) {}
    record Comparison(long changed, long overOne, long overFour, int max, double mae) {}

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        System.setProperty("dt.timings", "true");
        if (System.getProperty("device") == null) {
            try (var instance = VulkanInstance.open()) {
                var query = new DeviceQuery();
                for (var physical : query.enumerate(instance)) {
                    System.out.println(query.identity(physical).device() + " " + query.inspect(physical).name());
                }
            }
            if (args.length == 0) return;
            throw new IllegalArgumentException("请用 -Ddevice=<UUID> 指定测试设备");
        }
        var device = new DeviceId(UUID.fromString(System.getProperty("device")));
        if (args.length == 1 && args[0].equals("--verify")) {
            verify(device);
            return;
        }
        var extent = new Extent(Integer.getInteger("width", 1920), Integer.getInteger("height", 1080));
        String dump = System.getProperty("dump");
        String baseline = System.getProperty("baseline");
        var points = new HashSet<String>();
        if (dump != null || baseline != null) points.add("output");
        if (Boolean.getBoolean("check")) points.addAll(List.of("bvh", "trace"));
        if (System.getProperty("points") != null) points.addAll(List.of(System.getProperty("points").split(",")));
        var measurement = new MeasurementOptions(extent, Integer.getInteger("warmup", 60), frames,
                Float.parseFloat(System.getProperty("alpha", "1")), points);
        var defaults = RenderOptions.defaults();
        var options = new RenderOptions(Boolean.getBoolean("noAA") ? RenderOptions.AntiAliasing.OFF :
                Boolean.getBoolean("dtaa") ? RenderOptions.AntiAliasing.DTAA : RenderOptions.AntiAliasing.SMAA,
                Boolean.getBoolean("noRT") ? RenderOptions.Reflection.OFF : RenderOptions.Reflection.RT, defaults.reflectionScale(),
                !Boolean.getBoolean("noGI"),
                defaults.fog());
        for (String arg : args) {
            var scene = scene(Path.of(arg));
            var result = run(device, scene, options, measurement);
            report(scene.name, result);
            if (dump != null) {
                for (var entry : result.captures.entrySet()) {
                    String suffix = entry.getKey().equals("output") ? "rgba" : entry.getKey();
                    Files.write(Path.of(dump + "-" + scene.name + "." + suffix), entry.getValue());
                }
            }
            if (baseline != null) {
                var base = Files.readAllBytes(Path.of(baseline + "-" + scene.name + ".rgba"));
                System.out.println("RGBA " + scene.name + " " + compare(base, result.captures.get("output")));
            }
        }
    }

    static ReplayCase scene(Path path) throws Exception {
        if (path.toString().equals("cluster") || path.toString().matches("cluster-[0-9]+")) {
            String name = path.toString();
            int count = name.equals("cluster") ? 8192 : Integer.parseInt(name.substring(8));
            return new ReplayCase(name, TextureAtlas.build(List.of(Material.WHITE)), List.of(cluster(count)));
        }
        CompiledPlay play;
        try (var source = Play.load(path)) { play = CompiledPlay.compile(source); }
        var scene = play.createScene(new Vector3d(), new Quaterniond());
        var runtime = new KernelRuntime(RuntimeSide.CLIENT, new ImplementationBindings(Set.of(),
                Map.of(InputStateAccess.class, (InputStateAccess) key -> false)), 30, false, Runnable::run);
        var snaps = new ArrayList<RenderSnapshot>();
        runtime.inContext(() -> {
            scene.onStart();
            for (int i = 0; i < 8; ++i) scene.act(1f / 30);
            snaps.add(RenderSnapshot.capture(scene, 8));
            for (int i = 0; i < (Boolean.getBoolean("fixed") ? 0 : frames); ++i) {
                scene.act(1f / 30);
                snaps.add(RenderSnapshot.capture(scene, 9 + i));
            }
        });
        return new ReplayCase(path.getFileName().toString(), play.atlas(), snaps);
    }

    static Quaterniond rotation(Random rng) {
        return new Quaterniond(rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian()).normalize();
    }

    // 沿用 rand8192_L4 的随机流、模型共享与光源布局。
    static RenderSnapshot cluster(int count) {
        return RenderSnapshot.capture(clusterScene(count), 0);
    }

    static Scene clusterScene(int count) {
        Scene scene = new Scene(new Vector3d(), new Quaterniond());
        scene.camera().setPerspective(true);
        var rng = new Random(20261212L);
        var faces = Collections.nCopies(6, new BoxModel.FaceUV(true, 0, 0, 1, 1));
        BoxModel first = null;
        for (int i = 0; count > 0; ++i) {
            var center = new Vector3d(rng.nextDouble(-98,98), rng.nextDouble(40,196), rng.nextDouble(-35,35));
            var orientation = rotation(rng);
            double scale = rng.nextDouble(.6, 1.6);
            var q = new Random(9324789L + i * 7351341L);
            var boxes = new ArrayList<BoxModel.Box>();
            int sizeOfGroup = Math.min(128, count);
            while (boxes.size() < sizeOfGroup) {
                var p = new Vector3d(q.nextDouble(-14,14), q.nextDouble(-14,14), q.nextDouble(-14,14));
                if (p.lengthSquared() > 196) continue;
                var size = new Vector3d(q.nextDouble(1,4), q.nextDouble(1,4), q.nextDouble(1,4));
                boxes.add(new BoxModel.Box(0, p, size, rotation(q), false, faces));
            }
            var root = new BoxModel.Bone("root", -1, new Vector3d(), new Quaterniond());
            var model = i == 1 && sizeOfGroup == 128 ? first : new BoxModel("b" + i, List.of(root), boxes, Material.WHITE);
            if (i == 0) first = model;
            var actor = new DtActor(center, orientation) {
                { setModelState(() -> model); }
            };
            actor.setScale(new Vec3(scale, scale, scale));
            actor.setBasecolor(new Vec3(.3 + i%3*.3, .3 + i%4*.2, .7));
            actor.setMetalness(.85);
            actor.setRoughness(.12);
            actor.setEmission(.25);
            scene.addActor(actor);
            count -= sizeOfGroup;
        }
        for (int i = 0; i < 4; ++i) {
            var pos = new Vector3d(48*Math.sin(i*2.4), 35 + i*26, 15*Math.cos(i));
            scene.addActor(new Light(pos, 750, new Vector3d(1,1,1)));
        }
        return scene;
    }


    static ReplayResult run(DeviceId id, ReplayCase scene, RenderOptions options, MeasurementOptions m) {
        var reports = new ArrayList<FrameReport>();
        var captures = new LinkedHashMap<String, byte[]>();
        var snaps = scene.snaps;
        var first = snaps.getFirst();
        System.out.printf("%s %dx%d actors=%d lights=%d fog=%s%n", scene.name, m.extent.width(), m.extent.height(),
                first.actors().size(), first.lights().size(), first.fog());
        try (var instance = VulkanInstance.open()) {
            var plan = new DtDeviceValidator(new DeviceQuery()).requireReplay(instance, id, options);
            var target = new ReplayTarget(plan.render().formats().output());
            try (var device = VulkanDevice.open(plan.device());
                 var renderer = DtRenderer.open(device, new PlayAssets(scene.atlas), plan.render(), target)) {
                System.out.println("Device " + device.caps().name() + (plan.render().rayQuery() ? " Ray Query" : " LBVH"));
                for (int i = 0; i < m.warmup; ++i) {
                    int k = i % snaps.size();
                    render(renderer, new FrameInput(k == 0 ? null : snaps.get(k - 1), snaps.get(k), m.alpha, m.extent), CaptureRequest.NONE);
                }
                renderer.drain();
                while (renderer.pollReport().isPresent()) {}
                long start = System.nanoTime();
                FrameInput input = null;
                for (int i = 0; i < m.frames; ++i) {
                    input = snaps.size() == 1 ? new FrameInput(null, first, m.alpha, m.extent) :
                            new FrameInput(snaps.get(i), snaps.get(i + 1), m.alpha, m.extent);
                    render(renderer, input, CaptureRequest.NONE);
                    for (var report = renderer.pollReport(); report.isPresent(); report = renderer.pollReport()) reports.add(report.get());
                }
                renderer.drain();
                double wall = (System.nanoTime() - start) / 1e6 / m.frames;
                for (var report = renderer.pollReport(); report.isPresent(); report = renderer.pollReport()) reports.add(report.get());
                if (reports.size() != m.frames) throw new AssertionError("时间戳缺失 " + reports.size());
                long peak = device.memory().peakBytes();
                if (!m.points.isEmpty()) {
                    render(renderer, input, new CaptureRequest(m.points, captures::put));
                    renderer.drain();
                }
                return new ReplayResult(wall, reports, captures, peak);
            }
        }
    }

    private static void render(DtRenderer renderer, FrameInput input, CaptureRequest capture) {
        while (renderer.render(input, capture) instanceof DtRenderer.Deferred deferred) {
            if (deferred.reason() != DtRenderer.Reason.FRAME_SLOT) throw new IllegalStateException(deferred.toString());
        }
    }

    private static void report(String name, ReplayResult result) throws Exception {
        System.out.printf("wall %.4f ms/frame peak %.2f MiB%n", result.wallMs, result.peak / 1048576.0);
        stats("GPU", name, result.reports.stream().mapToDouble(FrameReport::gpuNs).toArray());
        stats("CPU", "prepare", result.reports.stream().mapToDouble(FrameReport::prepareNs).toArray());
        stats("CPU", "record", result.reports.stream().mapToDouble(FrameReport::recordNs).toArray());
        var labels = new LinkedHashSet<String>();
        for (var r : result.reports) labels.addAll(r.steps().keySet());
        for (String label : labels) stats("GPU", label, result.reports.stream().mapToDouble(r -> r.steps().getOrDefault(label, 0.0)).toArray());
        if (result.captures.containsKey("bvh") && result.captures.containsKey("trace")) {
            var digest = MessageDigest.getInstance("SHA-256");
            var bvh = ByteBuffer.wrap(result.captures.get("bvh")).order(ByteOrder.nativeOrder());
            var header = ByteBuffer.wrap(result.captures.get("trace")).order(ByteOrder.nativeOrder());
            digest.update(bvh.slice(0, 16 + 48 * bvh.getInt(4)));
            System.out.printf("CHECK %s leaves=%d volumes=%d overflow=%d tree=%s%n", name, bvh.getInt(8),
                    header.getInt(12), header.getInt(28), HexFormat.of().formatHex(digest.digest()));
        }
    }

    private static void stats(String kind, String label, double[] ns) {
        Arrays.sort(ns);
        System.out.printf("%s %-35s p50 %.4f p95 %.4f mean %.4f%n", kind, label, ns[ns.length/2]/1e6,
                ns[(int)Math.ceil(.95 * ns.length)-1]/1e6, Arrays.stream(ns).average().orElseThrow()/1e6);
    }

    /** 用同一设备检查容量替换、未提交帧、跨提交屏障和雾关闭期间的失效传播。 */
    private static void verifyDepthOrder(DeviceId id, double tilt, double scale, boolean perspective) {
        var root = new BoxModel.Bone("root", -1, new Vector3d(), new Quaterniond());
        var box = new BoxModel.Box(0, new Vector3d(), new Vector3d(20, 1, 20), new Quaterniond(),
                false, Collections.nCopies(6, new BoxModel.FaceUV(true, 0, 0, 1, 1)));
        var a = new BoxModel("a", List.of(root), List.of(box), Material.WHITE);
        var inset = new BoxModel.Box(0, new Vector3d(), new Vector3d(6.35, 1, 6.73),
                new Quaterniond().rotateY(0.31), false, box.faces());
        var b = new BoxModel("b", List.of(root), List.of(inset, box), Material.WHITE);
        var scene = new Scene(new Vector3d(), new Quaterniond().rotateX(tilt));
        scene.camera().setPerspective(perspective);
        // 首个 A 在视野外。镜面和相机背后的反射目标均由 B 与 A 重叠，按模型合批会让 A 抢先
        var actors = new ArrayList<DtActor>();
        // 左半屏再放一对更近的 A，验证距离优先于 ID
        var positions = List.of(new Vector3d(100, 5, 0), new Vector3d(0, 5, 0), new Vector3d(0, 5, 0),
                new Vector3d(0, -5, 0), new Vector3d(0, -5, 0), new Vector3d(-20, 4, 0), new Vector3d(-20, -4, 0));
        for (int i = 0; i < positions.size(); ++i) {
            var model = i == 1 || i == 3 ? b : a;
            var position = positions.get(i).mul(scale);
            if (i >= 5) position.y = Math.copySign(5 * scale - 0.01, position.y);
            var actor = new DtActor(position, new Quaterniond()) {
                { setModelState(() -> model); }
            };
            actor.setScale(new Vec3(scale, scale, scale));
            // 用自发光颜色区分竞争者，直接回读反照率和反射 HDR。
            actor.setBasecolor(i >= 5 ? new Vec3(1,0,0) : model == b ? new Vec3(0,1,0) : new Vec3(0,0,1));
            actor.setEmission(1);
            actor.setMetalness(1);
            actor.setRoughness(0);
            actors.add(actor);
        }
        actors.reversed().forEach(scene::addActor);
        var sample = new ReplayCase("同距竞争", TextureAtlas.build(List.of(Material.WHITE)), List.of(RenderSnapshot.capture(scene, 0)));
        var options = new RenderOptions(false, RenderOptions.Reflection.RT, 1, false, RenderOptions.defaults().fog());
        var result = run(id, sample, options, new MeasurementOptions(new Extent(256, 256), 1, 1, 1, Set.of("albedo", "reflection")));
        for (var key : List.of("albedo", "reflection")) {
            var data = ByteBuffer.wrap(result.captures.get(key)).order(ByteOrder.nativeOrder());
            int errors = 0;
            for (int y = 96; y < 160; ++y) for (int x = 96; x < 160; ++x) {
                int offset = (y * 256 + x) * 8;
                float red = Float.float16ToFloat(data.getShort(offset));
                float green = Float.float16ToFloat(data.getShort(offset + 2));
                if (x < 128 ? red < 0.9f : green < 0.9f)
                    ++errors;
            }
            if (errors != 0) throw new AssertionError(key + " 选面错误 " + errors
                    + " 倾角=" + tilt + " 缩放=" + scale + " 透视=" + perspective);
        }
    }

    /** 奇数视口交替渲染有、无几何的快照，检查分块队列和辅助图没有残留 */
    private static void verifyDtaa(DeviceId id, RenderOptions options, PlayAssets assets, RenderSnapshot scene) {
        var layout = TraceLayout.of(4, 0);
        if (!layout.fitsTiles(3840, 2160) || layout.fitsTiles(4096, 2160)) throw new AssertionError("分块表范围");
        var size = new Extent(1081, 733);
        var empty = RenderSnapshot.capture(new Scene(new Vector3d(), new Quaterniond(), 55), 0);
        try (var instance = VulkanInstance.open()) {
            var config = new DtDeviceValidator(new DeviceQuery()).requireReplay(instance, id, options);
            var target = new ReplayTarget(config.render().formats().output());
            try (var device = VulkanDevice.open(config.device());
                 var renderer = DtRenderer.open(device, assets, config.render(), target)) {
                byte[] first = null;
                for (var snapshot : List.of(scene, empty, scene)) {
                    var data = new HashMap<String, byte[]>();
                    var capture = new CaptureRequest(Set.of("output", "faceEdges", "reflectionFace"), data::put);
                    render(renderer, new FrameInput(null, snapshot, 1, size), capture);
                    renderer.drain();
                    int hits = options.reflectionScale() == 1f ? size.width() * size.height() * 4
                            : Math.ceilDiv(size.width(), 2) * Math.ceilDiv(size.height(), 2) * 8;
                    if (data.get("faceEdges").length != size.width() * size.height() * 8 ||
                            data.get("reflectionFace").length != hits) throw new AssertionError("DTAA 辅助图尺寸");
                    var output = data.get("output");
                    if (snapshot == empty) {
                        if (Arrays.equals(first, output)) throw new AssertionError("切换空场景未刷新");
                    } else if (first == null) first = output;
                    else if (!Arrays.equals(first, output)) throw new AssertionError("切换场景改变了相同快照的输出");
                }
            }
        }
    }

    /** 正交视口每单位 20 像素。灯心位于 x=-2，半影中心在 x=0，避开遮挡物本身 */
    private static void verifyArea(DeviceId id) {
        var scene = new Scene(new Vector3d(), new Quaterniond());
        scene.camera().setPerspective(false);
        var root = new BoxModel.Bone("root", -1, new Vector3d(), new Quaterniond());
        var faces = Collections.nCopies(6, new BoxModel.FaceUV(true, 0, 0, 1, 1));
        var wall = new BoxModel.Box(0, new Vector3d(), new Vector3d(10, 0.2, 6), new Quaterniond(), false, faces);
        var bar = new BoxModel.Box(0, new Vector3d(), new Vector3d(0.35, 0.01, 1.5), new Quaterniond(), false, faces);
        var panel = new BoxModel("wall", List.of(root), List.of(wall), Material.WHITE);
        var blocker = new BoxModel("bar", List.of(root), List.of(bar), Material.WHITE);
        scene.addActor(new DtActor(new Vector3d(0, 6, 0), new Quaterniond()) {
            { setModelState(() -> panel); setRoughness(0.8); }
        });
        var lamp = new Light(new Vector3d(-2, 1, 0), 8, new Vector3d(1));
        lamp.setType(Light.Type.AREA);
        lamp.setRadius(2);
        scene.addActor(lamp);
        if (lamp.spread() != 180) throw new AssertionError("默认面光扩散角");
        var wide = RenderSnapshot.capture(scene, 0);
        lamp.setSpread(-1);
        if (lamp.spread() != 0) throw new AssertionError("扩散角下限");
        var parallel = RenderSnapshot.capture(scene, 1);
        lamp.setSpread(45);
        var cone = RenderSnapshot.capture(scene, 2);
        lamp.setSpread(181);
        if (lamp.spread() != 180) throw new AssertionError("扩散角上限");
        scene.addActor(new DtActor(new Vector3d(-1, 3.4, 0), new Quaterniond()) {
            { setModelState(() -> blocker); }
        });
        var shadow = RenderSnapshot.capture(scene, 3);
        // 面光排在所有点光之后。移到最后一个缓存槽，验证层号超过旧的 6 位范围
        for (int i = 1; i < TraceLayout.SHADOW_LIGHTS; ++i) {
            scene.addActor(new Light(new Vector3d(i, 8, 0), 1, new Vector3d(0)));
        }
        var lastSlot = RenderSnapshot.capture(scene, 4);
        var options = new RenderOptions(false, RenderOptions.Reflection.OFF, 1, false, RenderOptions.defaults().fog());
        var size = new Extent(320, 200);
        var assets = new PlayAssets(TextureAtlas.build(List.of(Material.WHITE)));
        try (var instance = VulkanInstance.open()) {
            var config = new DtDeviceValidator(new DeviceQuery()).requireReplay(instance, id, options);
            var target = new ReplayTarget(config.render().formats().output());
            try (var device = VulkanDevice.open(config.device());
                 var renderer = DtRenderer.open(device, assets, config.render(), target)) {
                float unblocked = 0;
                for (var snapshot : List.of(wide, parallel, cone, shadow, lastSlot, wide)) {
                    var data = new HashMap<String, byte[]>();
                    render(renderer, new FrameInput(null, snapshot, 1, size), new CaptureRequest(Set.of("primary"), data::put));
                    renderer.drain();
                    var hdr = ByteBuffer.wrap(data.get("primary")).order(ByteOrder.nativeOrder());
                    int row = size.width() * (size.height() / 2);
                    float center = Float.float16ToFloat(hdr.getShort(8 * (row + 120)));
                    float edge = Float.float16ToFloat(hdr.getShort(8 * (row + 160)));
                    float outer = Float.float16ToFloat(hdr.getShort(8 * (row + 220)));
                    if (!(center > 0 && Float.isFinite(center) && Float.isFinite(edge) && Float.isFinite(outer)))
                        throw new AssertionError("面光亮度错误 " + center + " " + edge + " " + outer);
                    if (snapshot == wide) {
                        if (edge <= 0 || outer <= 0 || (unblocked > 0 && unblocked != edge))
                            throw new AssertionError("半球发光或移除遮挡物错误");
                        unblocked = edge;
                    } else if (snapshot == parallel && (edge != 0 || outer != 0)) {
                        throw new AssertionError("平行光越过灯面轮廓");
                    } else if (snapshot == cone && (edge <= 0 || outer != 0)) {
                        throw new AssertionError("45 度光束范围错误");
                    } else if ((snapshot == shadow || snapshot == lastSlot) &&
                            !(edge > unblocked * 0.1 && edge < unblocked * 0.9)) {
                        throw new AssertionError("半影可见性错误 " + edge + "/" + unblocked);
                    }
                }
            }
        }
    }

    /** 同一灯在 8、16、32 灯档以及灯表多层之间移动，墙后的灯不能改变可见面 */
    private static void verifyLightTiles(DeviceId id, RenderOptions options, PlayAssets assets) {
        var layout = TraceLayout.of(TraceLayout.SHADOW_LIGHTS, 0);
        if (!layout.fitsLightMasks(3840, 2160, 129) || layout.fitsLightMasks(8192, 8192, 257))
            throw new AssertionError("主画面灯表容量");
        var root = new BoxModel.Bone("root", -1, new Vector3d(), new Quaterniond());
        var faces = Collections.nCopies(6, new BoxModel.FaceUV(true, 0, 0, 1, 1));
        var box = new BoxModel.Box(0, new Vector3d(), new Vector3d(12, 0.1, 8), new Quaterniond(), false, faces);
        var wall = new BoxModel("wall", List.of(root), List.of(box), Material.WHITE);
        var scene = new Scene(new Vector3d(), new Quaterniond(), 63);
        scene.addActor(new DtActor(new Vector3d(0, 5, 0), new Quaterniond()) {
            { setModelState(() -> wall); setRoughness(0.8); }
        });
        var left = new Light(new Vector3d(-2, 3, 1), 6, new Vector3d(1, 0, 0));
        scene.addActor(left);
        var right = new Light(new Vector3d(2, 1, -1), 7, new Vector3d(0, 1, 0));
        right.setType(Light.Type.AREA);
        right.setRadius(1.5);
        right.setSpread(34);
        scene.addActor(right);
        var levels = new ArrayList<RenderSnapshot>();
        int lights = 2;
        for (int limit : new int[]{2, 6, 8, 9, 12, 16, 17, 32, 33, 130}) {
            for (; lights < limit; ++lights)
                scene.addActor(new Light(new Vector3d(0, 8, 0), 1, new Vector3d(0, 0, 1)));
            levels.add(RenderSnapshot.capture(scene, limit));
        }
        // 降档时复用已扩容的 SSBO，覆盖引用区和软件射线束起点变化。
        levels.addAll(List.copyOf(levels).reversed());
        try (var instance = VulkanInstance.open()) {
            var config = new DtDeviceValidator(new DeviceQuery()).requireReplay(instance, id, options);
            var target = new ReplayTarget(config.render().formats().output());
            try (var device = VulkanDevice.open(config.device());
                 var renderer = DtRenderer.open(device, assets, config.render(), target)) {
                byte[] reference = null;
                var extent = new Extent(159, 97);
                for (var snap : levels) {
                    var data = new HashMap<String, byte[]>();
                    render(renderer, new FrameInput(null, snap, 1, extent), new CaptureRequest(Set.of("output"), data::put));
                    renderer.drain();
                    byte[] image = data.get("output");
                    if (reference == null) {
                        reference = image;
                        int red = 0, green = 0;
                        for (int i = 0; i < image.length; i += 4) {
                            red = Math.max(red, image[i] & 255);
                            green = Math.max(green, image[i+1] & 255);
                        }
                        if (red == 0 || green == 0) throw new AssertionError("点光或面光缺失");
                    } else if (compare(reference, image).max() > 1) {
                        throw new AssertionError("灯表改变照明 " + snap.step());
                    }
                }
            }
        }
    }

    /** 平行面光沿 +X 穿过中心视线。直接积分的解析值可独立检查距离、方向和重复遮挡。 */
    private static void verifyFog(DeviceId id) {
        var scene = new Scene(new Vector3d(), new Quaterniond());
        scene.setFogDensity(0.2);
        scene.setFogColor(new Vec3(1, 0.5, 0.25));
        var light = new Light(new Vector3d(-2, 3, 0), 16, new Vector3d(1));
        light.lookAt(new Vec3(2, 3, 0));
        light.setType(Light.Type.AREA);
        light.setRadius(2);
        light.setSpread(0);
        scene.addActor(light);
        var clear = RenderSnapshot.capture(scene, 0);

        var root = new BoxModel.Bone("root", -1, new Vector3d(), new Quaterniond());
        var faces = Collections.nCopies(6, new BoxModel.FaceUV(true, 0, 0, 1, 1));
        var blade = new BoxModel.Box(0, new Vector3d(), new Vector3d(0.05, 0.5, 0.8), new Quaterniond(), false, faces);
        var model = new BoxModel("blade", List.of(root), List.of(blade), Material.WHITE);
        var mask = new DtActor(new Vector3d(-1, 3, 0), new Quaterniond()) {
            { setModelState(() -> model); }
        };
        scene.addActor(mask);
        var blocked = RenderSnapshot.capture(scene, 1);
        mask.setScale(new Vec3(-1, 1, 1));
        var mirrored = RenderSnapshot.capture(scene, 2);
        mask.setScale(new Vec3(0, 1, 1));
        var flat = RenderSnapshot.capture(scene, 3);
        scene.addActor(new DtActor(new Vector3d(-1, 3, 0), new Quaterniond()) {
            { setModelState(() -> model); }
        });
        var duplicate = RenderSnapshot.capture(scene, 4);
        var second = new Light(new Vector3d(2, 3, 0), 8, new Vector3d(1));
        second.lookAt(new Vec3(-2, 3, 0));
        second.setType(Light.Type.AREA);
        second.setRadius(2);
        second.setSpread(0);
        scene.addActor(second);
        var pair = RenderSnapshot.capture(scene, 5);
        second.setIntensity(0);
        // 强面光排在弱点光之后，分别覆盖奇数灯号打包和超出槽数时的强光选择
        scene.camera().setPerspective(true);
        scene.camera().setFov(75);
        light.setSpread(0.00012);
        for (int i = 0; i < 16; ++i)
            scene.addActor(new Light(new Vector3d(-3, 3, i), 1e-8, new Vector3d(1)));
        var odd = RenderSnapshot.capture(scene, 6);
        for (int i = 16; i < TraceLayout.FOG_LIGHTS; ++i)
            scene.addActor(new Light(new Vector3d(-3, 3, i), 1e-8, new Vector3d(1)));
        var narrow = RenderSnapshot.capture(scene, 6);

        // 从外面看完整外壳与上面的实心挡片等价。移到壳内时，外灯到中心视线的光路全部被挡住。
        var room = new Scene(new Vector3d(), new Quaterniond());
        room.setFogDensity(0.2);
        room.setFogColor(new Vec3(1, 0.5, 0.25));
        var outside = new Light(new Vector3d(-2, 3, 0), 16, new Vector3d(1));
        outside.lookAt(new Vec3(2, 3, 0));
        outside.setType(Light.Type.AREA);
        outside.setRadius(2);
        outside.setSpread(0);
        room.addActor(outside);
        var shell = new Boundary(new Vector3d(-1, 3, 0), new Quaterniond(), Boundary.EdgeType.INNER,
                Boundary.AppearanceType.SOLID, Boundary.CollisionType.VOID, 0.02, 0.8, 0.8, 0.05, 0.05, 0.5, 0.5);
        room.addActor(shell);
        var enclosed = RenderSnapshot.capture(room, 7);
        shell.setPosition(new Vec3(0, 0, 0));
        shell.setAll(0.1, 1.1, 1.1, 1, 1, 5, 1);
        var inside = RenderSnapshot.capture(room, 8);

        // 三路光分别写 RGB。同一个扇区内有多重遮挡，调光时可见区间应保持一致。
        var ramp = new Scene(new Vector3d(), new Quaterniond());
        ramp.setFogDensity(0.2);
        ramp.setFogColor(new Vec3(1, 1, 1));
        var layers = new BoxModel("layers", List.of(root), Collections.nCopies(32, blade), Material.WHITE);
        ramp.addActor(new DtActor(new Vector3d(-1, 3, 0), new Quaterniond()) {
            { setModelState(() -> layers); }
        });
        var lamps = List.of(new Light(new Vector3d(-2, 3, 0), 0.25, new Vector3d(1, 0, 0)),
                new Light(new Vector3d(-2, 3.2, 0), 0.25, new Vector3d(0, 1, 0)),
                new Light(new Vector3d(-2, 2.8, 0), 0.25, new Vector3d(0, 0, 1)));
        lamps.forEach(ramp::addActor);
        var dim = RenderSnapshot.capture(ramp, 9);
        lamps.forEach(l -> l.setIntensity(16));
        var bright = RenderSnapshot.capture(ramp, 10);

        var size = new Extent(321, 201);
        var options = new RenderOptions(false, RenderOptions.Reflection.OFF, 1, false, new RenderOptions.FogOptions(1, 321));
        var assets = new PlayAssets(TextureAtlas.build(List.of(Material.WHITE)));
        // 视线与光束交于 y ∈ [2,4]，额外光程为 2。挡片截去 [2.5,3.5]。
        double full = Math.exp(-0.8) - Math.exp(-1.2);
        double shaded = full - (Math.exp(-0.9) - Math.exp(-1.1));
        try (var instance = VulkanInstance.open()) {
            var config = new DtDeviceValidator(new DeviceQuery()).requireReplay(instance, id, options);
            var target = new ReplayTarget(config.render().formats().output());
            try (var device = VulkanDevice.open(config.device());
                 var renderer = DtRenderer.open(device, assets, config.render(), target)) {
                // 奇数宽高覆盖最后一组不完整的像素，同时检查两灯和通用补算路径。
                var large = new Extent(2561, 1441);
                for (var snap : List.of(clear, blocked, mirrored, flat, duplicate, pair, odd, narrow, enclosed, inside, clear)) {
                    var extent = snap == pair || snap == narrow ? large : size;
                    var data = new HashMap<String, byte[]>();
                    render(renderer, new FrameInput(null, snap, 1, extent), new CaptureRequest(Set.of("fog"), data::put));
                    renderer.drain();
                    var fog = ByteBuffer.wrap(data.get("fog")).order(ByteOrder.nativeOrder());
                    double expected = snap == clear ? full : snap == inside ? 0.0 : shaded;
                    if (snap == pair) expected += 0.5 * full;
                    int center = 8 * (extent.width() * (extent.height() / 2) + extent.width() / 2);
                    for (int c = 0; c < 3; ++c) {
                        float value = Float.float16ToFloat(fog.getShort(center + 2 * c));
                        if (!(Math.abs(value - expected / (1 << c)) < 0.001))
                            throw new AssertionError("体积光区间积分 " + value + " 预期 " + expected / (1 << c));
                    }
                    float opacity = Float.float16ToFloat(fog.getShort(center + 6));
                    float beyond = Float.float16ToFloat(fog.getShort(8 * (extent.width() / 2)));
                    double expectedOpacity = snap == inside ? 1.0 - Math.exp(-0.2 * 4.9) : 1.0;
                    if (!(Math.abs(opacity - expectedOpacity) < 0.001) || beyond != 0)
                        throw new AssertionError("雾不透明度 " + opacity + " 光束外亮度 " + beyond);
                }
                int offset = 8 * (size.width() * (size.height() / 2) + size.width() / 2);
                var rgb = new float[3];
                for (var snap : List.of(dim, bright)) {
                    var data = new HashMap<String, byte[]>();
                    render(renderer, new FrameInput(null, snap, 1, size), new CaptureRequest(Set.of("fog"), data::put));
                    renderer.drain();
                    var fog = ByteBuffer.wrap(data.get("fog")).order(ByteOrder.nativeOrder());
                    for (int c = 0; c < 3; ++c) {
                        float value = Float.float16ToFloat(fog.getShort(offset + 2 * c));
                        if (snap == dim) rgb[c] = value;
                        else if (!(value > 0 && Math.abs(value - 64 * rgb[c]) < 0.001 * value))
                            throw new AssertionError("多灯雾调光不成比例 " + rgb[c] + " → " + value);
                    }
                }
            }
        }
    }

    private static void verifyShadowGrid() {
        int[] lights = {0, 8, 9, 8, 7, 6, 8, 16, 17, 16, 13, 12, 16, 32, 8, 0};
        int[] sizes = {160, 160, 112, 112, 112, 160, 160, 112, 80, 80, 80, 112, 112, 80, 160, 160};
        TraceLayout current = null;
        long max = TraceLayout.of(32, 37).requiredBytes();
        for (int i = 0; i < lights.length; ++i) {
            current = TraceLayout.fit(lights[i], 37, current);
            if (current.faceSize() != sizes[i] || current.shadowLights() != lights[i] ||
                    current.cells() != 6L * lights[i] * sizes[i] * sizes[i] || current.requiredBytes() > max ||
                    (lights[i] >= 8 && current.requiredBytes() != max) ||
                    current.reflectionBounds().offset() + current.reflectionBounds().bytes() > current.requiredBytes() ||
                    current.reflectionBounds().offset() != current.volumeGrid().offset() + current.volumeGrid().bytes())
                throw new AssertionError("阴影方向格布局 " + current);
        }
    }

    private static void verifyFogGrid() {
        // 交叉检查 Java 预算和着色器使用的字偏移，包含单盒、灯号打包边界和无法投影的情况
        for (int lamps : new int[]{0, 1, 2, 16, 17, 28, 32, 33, 65536, 65537}) {
            for (int boxes : new int[]{0, 1, 16, 128, 256, 512, 600, 16384, 65535, Integer.MAX_VALUE}) {
                for (long sparse : new long[]{0, 3840L * 2160, 32768L * 32768}) {
                    var g = TraceLayout.fogGrid(lamps, boxes, sparse);
                    long bins = (long) g.lights() * g.sectors();
                    long firstReference = 72L * g.lights() * boxes;
                    long used = 4 + 8192 + firstReference + bins * g.references();
                    if (used > 2L * 65535 * 16 || bins > 8192 || g.lights() > lamps ||
                            g.lights() > (lamps > 65536 ? 16 : 32) ||
                            (g.coversAll(lamps, boxes) && boxes != 0 && lamps != 0 &&
                                    (g.lights() != lamps || 12L * g.lights() * g.references() != firstReference ||
                                            (lamps <= 2 && g.sectors() != 512)))) {
                        throw new AssertionError("雾投影预算越界 " + g);
                    }
                }
            }
        }
        if (TraceLayout.fogGrid(32, 1, 0).lights() != 32 ||
                TraceLayout.fogGrid(32, 65535, 0).lights() != 0) {
            throw new AssertionError("雾投影未随几何规模调整");
        }
    }

    private static void verify(DeviceId id) {
        verifyShadowGrid();
        verifyFogGrid();
        verifyArea(id);
        verifyFog(id);
        for (double tilt : new double[]{0, 0.137, -0.213}) verifyDepthOrder(id, tilt, 1, true);
        verifyDepthOrder(id, 0.137, 100, true);
        verifyDepthOrder(id, 0.137, 1, false);
        var defaults = RenderOptions.defaults();
        var options = new RenderOptions(Boolean.getBoolean("dtaa") ? RenderOptions.AntiAliasing.DTAA :
                RenderOptions.AntiAliasing.SMAA, defaults.reflection(), 0.5f, true, defaults.fog());
        var assets = new PlayAssets(TextureAtlas.build(List.of(Material.WHITE)));
        var base = clusterScene(511);
        for (int i = 0; i < 4; ++i) base.addActor(new Light(new Vector3d(i, 76, 9), 10, new Vector3d(1)));
        var small = RenderSnapshot.capture(base, 0);
        verifyLightTiles(id, new RenderOptions(options.antiAliasing(), options.reflection(), 0.5f, false,
                options.fog()), assets);
        if (options.dtaa()) {
            verifyDtaa(id, options, assets, small);
            var full = new RenderOptions(options.antiAliasing(), options.reflection(), 1f, options.radiosity(),
                    options.fog());
            verifyDtaa(id, full, assets, small);
        }
        var scene = clusterScene(513);
        for (int i = 0; i < 7; ++i) scene.addActor(new Light(new Vector3d(i, 84, 18), 10, new Vector3d(1)));
        for (int i = 0; i < 2; ++i) {
            var light = new Light(new Vector3d(5 * i, 88, 7), 25, new Vector3d(1));
            light.setType(Light.Type.AREA);
            light.setRadius(1.5);
            scene.addActor(light);
        }
        var large = RenderSnapshot.capture(scene, 1);
        scene.setFogDensity(0.012);
        var mist = RenderSnapshot.capture(scene, 2);
        var actor = (DtActor) scene.getChildren().get(0);
        actor.setScale(new Vec3(0, -1, 1));
        var collapsed = RenderSnapshot.capture(scene, 3);
        actor.setPosition(new Vec3(1, 30, 2));
        actor.setScale(new Vec3(-1, 2, 1));
        var moved = RenderSnapshot.capture(scene, 4);
        actor.setRoughness(0.6);
        scene.camera().setPosition(new Vec3(0, 1, 0));
        scene.addActor(new Light(new Vector3d(1, 15, 0), 2, new Vector3d(1)));
        var relit = RenderSnapshot.capture(scene, 5);
        var extent = new Extent(321, 179);
        var query = new DeviceQuery();
        var validator = new DtDeviceValidator(query);
        try (var instance = VulkanInstance.open()) {
            var plan = validator.requireReplay(instance, id, options);
            var off = new RenderOptions(false, RenderOptions.Reflection.OFF, 1,
                    false, defaults.fog());
            if (plan.render().formats().geometry().size() != (options.dtaa() ? 5 : 4) ||
                    validator.requireReplay(instance, id, off).render().formats().geometry().size() != 4) {
                throw new AssertionError("颜色附件数量");
            }
            var config = plan.render();
            var packer = new ScenePacker();
            var compiler = new PlanCompiler();
            try (var device = VulkanDevice.open(plan.device())) {
                var ring = new FrameRing(device);
                var resources = new DtResources(config, device.memory());
                var outputs = new ReplayTarget(config.formats().output());
                var schedule = new DtSchedule(device, config);
                var recorder = new Recorder(device);
                long previousBytes = 0;
                var sequence = new ArrayList<>(List.of(small, large, small, large, mist, mist, collapsed, moved, relit));
                int returned = sequence.size();
                sequence.addAll(Collections.nCopies(10, small));
                sequence.add(cluster(0));
                try {
                    outputs.configure(device, extent);
                    for (int i = 0; i < sequence.size(); ++i) {
                        long done = Math.max(0, device.queue().lastSubmitted() - 1);
                        if (device.queue().await(done, java.time.Duration.ofSeconds(20)) != SubmissionQueue.WaitResult.COMPLETE) {
                            throw new AssertionError("超时");
                        }
                        ring.poll(done, report -> {});
                        device.memory().collect(done);
                        if (i == 2 && previousBytes != device.memory().allocatedBytes()) throw new AssertionError("取消帧泄漏资源");
                        if (i == 6) {
                            extent = new Extent(719, 407);
                            outputs.configure(device, extent);
                        }
                        var slot = ring.tryAcquire(done).orElseThrow();
                        var output = outputs.tryAcquire().orElseThrow();
                        var packed = packer.pack(new FrameInput(null, sequence.get(i), 1, extent), assets);
                        var prepared = resources.prepare(packed, output);
                        if (i == 1 && (!prepared.delta().trace() || prepared.trace().layout().shadowLights() != large.lights().size())) {
                            throw new AssertionError("阴影池扩容未失效");
                        }
                        if (i == 2 && (prepared.delta().relight() || prepared.delta().trace()
                                || prepared.trace().layout().faceSize() != 160))
                            throw new AssertionError("取消帧覆盖旧输入或变更布局");
                        // 从中档回到 8 灯。取消一次准备，检查余量只按成功提交计数
                        if (i == returned + 3) {
                            resources.discard(prepared);
                            prepared = resources.prepare(packed, output);
                        }
                        if (i >= returned && sequence.get(i) == small) {
                            int age = i - returned;
                            if (prepared.trace().layout().faceSize() != (age < 8 ? 112 : 160)
                                    || prepared.delta().trace() != (age == 0 || age == 8))
                                throw new AssertionError("阴影档位回收或失效错误 " + age);
                        }
                        if ((i == 4 || i == 5) && (prepared.delta().relight() || prepared.delta().trace())) {
                            throw new AssertionError("切换或保留雾不应重建表面阴影体");
                        }
                        if (i == 1) {
                            resources.discard(prepared);
                            outputs.cancel(output);
                            ring.cancel(slot);
                            continue;
                        }
                        var steps = schedule.plan(prepared, CaptureRequest.NONE, slot);
                        var compiled = compiler.compile(steps, compiler.lastSubmitted());
                        var labels = compiled.steps().stream().map(s -> s.step().label()).toList();
                        if (labels.contains("DTAA.resolve") != options.dtaa()
                                || labels.contains("Output") == options.dtaa()
                                || (prepared.screen().geometry().faceEdges() != null) != options.dtaa()
                                || (prepared.screen().reflectionFace() != null) != options.dtaa()
                                || (prepared.screen().composed() != null) != options.smaa()
                                || labels.contains("SMAA.main.blend") != options.smaa()
                                || labels.contains("SMAA.reflection.blend") != options.smaa())
                            throw new AssertionError("抗锯齿路径与配置不符");
                        if (i == 8 && labels.contains("World.instances")) throw new AssertionError("非空间变更触发几何构建");
                        if (config.rayQuery()) {
                            if (labels.stream().anyMatch(k -> k.startsWith("LBVH.") || k.equals("Reflection.bounds")))
                                throw new AssertionError("硬件路径执行软件建树或射线束剔除");
                            if (labels.contains("RT.BLAS") != (i == 0) ||
                                    labels.contains("RT.build") != (i == 0 || i == 3 || i == returned || i == sequence.size() - 1) ||
                                    labels.contains("RT.update") != (i == 6 || i == 7))
                                throw new AssertionError("硬件构建失效范围 " + labels);
                        } else if (i == 0 && !labels.contains("LBVH.small")) throw new AssertionError("小树");
                        if (i == 3 && ((!config.rayQuery() && !labels.contains("LBVH.topology")) || !labels.contains("Primary.fallback"))) {
                            throw new AssertionError("并行建树或面光回退");
                        }
                        boolean fog = prepared.scene().fog().enabled();
                        if (labels.contains("Fog.scatter") != fog || labels.contains("Fog.resolve") != fog) {
                            throw new AssertionError("雾阶段启用错误");
                        }
                        if (fog && (prepared.lighting().fog().width() != extent.width() ||
                                prepared.lighting().fog().height() != extent.height())) {
                            throw new AssertionError("雾合成输出与视口不匹配");
                        }
                        var recorded = recorder.record(slot, compiled);
                        long serial = device.queue().submit(recorded, output.sync());
                        ring.submitted(slot, serial);
                        compiler.commit(compiled, serial);
                        resources.commit(prepared);
                        schedule.commit(prepared);
                        outputs.publish(output, serial);
                        if (i == 0) previousBytes = device.memory().allocatedBytes();
                    }
                    // 零等待触发超时或命中已完成提交, 两种情况下都必须能安全拆除帧槽
                    var queue = device.queue();
                    int result = queue.awaitForClose(java.time.Duration.ZERO);
                    if (result != org.lwjgl.vulkan.VK13.VK_TIMEOUT) SubmissionQueue.checkClose(result);
                    if (queue.completed() < queue.lastSubmitted()) throw new AssertionError("关闭等待提前返回");
                    System.out.println("关闭等待 VkResult=" + result);
                } finally {
                    int status = device.queue().awaitForClose(java.time.Duration.ofSeconds(30));
                    try (ring; schedule; resources; outputs) {
                        SubmissionQueue.checkClose(status);
                    }
                }
                System.out.println("通过附件、扩容与取消、加速结构、退化变换、半影与扩散角、雾区间与灯数回退、改尺寸及两槽复用检查");
            }
        }
    }

    static Comparison compare(byte[] baseline, byte[] candidate) {
        if (baseline.length != candidate.length) throw new IllegalArgumentException("图像长度不同");
        long changed = 0, overOne = 0, overFour = 0, total = 0;
        int max = 0;
        for (int i = 0; i < baseline.length; i += 4) {
            int diff = 0;
            for (int j = i; j < i + 4; j++) {
                int error = Math.abs((baseline[j] & 255) - (candidate[j] & 255));
                total += error;
                diff = Math.max(diff, error);
            }
            if (diff != 0) ++changed;
            if (diff > 1) ++overOne;
            if (diff > 4) ++overFour;
            max = Math.max(max, diff);
        }
        return new Comparison(changed, overOne, overFour, max, (double) total / baseline.length);
    }
}
