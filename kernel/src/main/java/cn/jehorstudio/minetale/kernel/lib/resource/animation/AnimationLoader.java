package cn.jehorstudio.minetale.kernel.lib.resource.animation;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.Animation.*;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathParser;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value.Constant;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 移植自 GeckoLib 5 BakedAnimationsAdapter。时间统一使用 JSON 秒，三个轴共享帧时间。 */
public final class AnimationLoader {
    private AnimationLoader() {}

    private static final Map<Model.Geckolib, Map<String, Animation>> CACHE = new ConcurrentHashMap<>();

    public static Map<String, Animation> loadCached(Model.Geckolib model) {
        return CACHE.computeIfAbsent(model, key -> {
            String id = key.getModelID();
            String path = id.substring(id.indexOf(':') + 1);
            String file = "/assets/model/geckolib/" + path + "/" +
                    path.substring(path.lastIndexOf('/') + 1) + ".animation.json";
            try (var stream = AnimationLoader.class.getResourceAsStream(file)) {
                return stream == null ? Map.of() : load(stream);
            } catch (IOException e) {
                throw new UncheckedIOException(file, e);
            }
        });
    }

    public static Map<String, Animation> load(InputStream stream) {
        var animations = new LinkedHashMap<String, Animation>();
        for (var entry : new JsonReader().parse(stream).require("animations")) {
            try {
                animations.put(entry.name, bakeAnimation(entry));
            } catch (RuntimeException e) {
                // 单个动作损坏时，其余动作仍可加载。
                System.getLogger(AnimationLoader.class.getName()).log(System.Logger.Level.ERROR,
                        "动画解析失败 " + entry.name, e);
            }
        }
        return Map.copyOf(animations);
    }

    private static Animation bakeAnimation(JsonValue obj) {
        Loop loop = switch (obj.getString("loop", "false").toLowerCase(Locale.ROOT)) {
            case "loop", "true" -> Loop.LOOP;
            case "hold_on_last_frame" -> Loop.HOLD;
            default -> Loop.ONCE;
        };
        var bones = new LinkedHashMap<String, BoneAnimation>();
        double length = 0;
        if (obj.has("bones")) {
            for (var entry : obj.get("bones")) {
                var scale = getKeyframes(entry.get("scale"));
                var position = getKeyframes(entry.get("position"));
                var rotation = getKeyframes(entry.get("rotation"));
                bones.put(entry.name, new BoneAnimation(rotation, position, scale, loop == Loop.LOOP));
                for (var frames : List.of(rotation, position, scale)) {
                    if (!frames.isEmpty()) length = Math.max(length, frames.getLast().time());
                }
            }
        }
        return new Animation(obj.name, obj.getDouble("animation_length", length == 0 ? Double.MAX_VALUE : length),
                loop, Collections.unmodifiableMap(bones), markers(obj));
    }

    // 对应 GeckoLib KeyFramesAdapter，保留事件数据供引擎读取。
    private static KeyframeMarkers markers(JsonValue obj) {
        var sounds = new ArrayList<Sound>();
        var particles = new ArrayList<Particle>();
        var instructions = new ArrayList<Instruction>();
        if (obj.has("sound_effects")) {
            for (var entry : obj.get("sound_effects"))
                sounds.add(new Sound(Double.parseDouble(entry.name), entry.getString("effect")));
        }
        if (obj.has("particle_effects")) {
            for (var entry : obj.get("particle_effects"))
                particles.add(new Particle(Double.parseDouble(entry.name), entry.getString("effect", ""),
                        entry.getString("locator", ""), entry.getString("pre_effect_script", "")));
        }
        if (obj.has("timeline")) {
            for (var entry : obj.get("timeline")) {
                String value = entry.isArray() ? Arrays.toString(entry.asStringArray())
                        : entry.isValue() ? entry.asString() : "";
                instructions.add(new Instruction(Double.parseDouble(entry.name), value));
            }
        }
        return new KeyframeMarkers(List.copyOf(sounds), List.copyOf(particles), List.copyOf(instructions));
    }

    private static List<Keyframe> getKeyframes(JsonValue element) {
        if (element == null) return List.of();
        if (!element.isObject() || element.has("vector"))
            return List.of(frame(0, element, null, element.name));

        var frames = new ArrayList<Keyframe>();
        for (var entry : element) {
            double time = Double.parseDouble(entry.name);
            if (!Double.isFinite(time) || time < 0) throw new IllegalArgumentException(entry.name);
            if (entry.isObject() && !entry.has("vector")) {
                if (entry.has("pre"))
                    frames.add(frame(time == 0 ? 0 : time - 0.001, entry.get("pre"), null, element.name));
                if (entry.has("post"))
                    frames.add(frame(time, entry.get("post"), entry.getString("lerp_mode", null), element.name));
                else if (!entry.has("pre")) throw new IllegalArgumentException(entry.toString());
            } else {
                frames.add(frame(time, entry, null, element.name));
            }
        }
        frames.sort(Comparator.comparingDouble(Keyframe::time));
        return List.copyOf(frames);
    }

    private static Handle handle(JsonValue entry, String side, String channel) {
        var value = entry.get(side);
        var time = entry.get(side + "_time");
        if (value == null && time == null) return Handle.ZERO;
        if (value == null || time == null || value.size != 3 || time.size != 3)
            throw new IllegalArgumentException("贝塞尔控制柄格式错误 " + side);
        double x = value.getDouble(0);
        double y = value.getDouble(1);
        if ("rotation".equals(channel) || "position".equals(channel)) x = -x;
        if ("rotation".equals(channel)) y = -y;
        return new Handle(time.getDouble(0), time.getDouble(1), time.getDouble(2),
                x, y, value.getDouble(2));
    }

    private static Keyframe frame(double time, JsonValue entry, String mode, String channel) {
        String easing = mode == null ? entry.getString("easing", "linear") : mode;
        Double arg = entry.has("easingArgs") && entry.get("easingArgs").size > 0
                ? entry.get("easingArgs").getDouble(0) : null;
        var vector = entry;
        if (entry.isObject())
            vector = entry.require(entry.has("vector") ? "vector" : entry.has("pre") ? "pre" : "post");
        var type = EasingType.fromString(easing.toLowerCase(Locale.ROOT));
        var left = type == EasingType.BEZIER ? handle(entry, "left", channel) : Handle.ZERO;
        var right = type == EasingType.BEZIER ? handle(entry, "right", channel) : Handle.ZERO;
        if (vector.isValue()) {
            var value = parse(vector);
            return new Keyframe(time, value, value, value, type, arg, left, right);
        }
        if (!vector.isArray() || vector.size != 3) throw new IllegalArgumentException(vector.toString());
        return new Keyframe(time, parse(vector.get(0)), parse(vector.get(1)), parse(vector.get(2)), type, arg, left, right);
    }

    private static MathValue parse(JsonValue value) {
        if (value.isNumber()) return new Constant(value.asDouble());
        if (!value.isString()) throw new IllegalArgumentException(value.toString());
        try {
            return new Constant(Double.parseDouble(value.asString()));
        } catch (NumberFormatException ignored) {
            return MathParser.compileMolang(value.asString());
        }
    }
}
