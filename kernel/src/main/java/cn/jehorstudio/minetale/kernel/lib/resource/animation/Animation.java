package cn.jehorstudio.minetale.kernel.lib.resource.animation;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value.Constant;
import org.joml.Vector3d;

import java.util.List;
import java.util.Map;

/** 同一份动画可以绑定到骨骼排列不同的模型 */
public record Animation(String name, double length, Loop loop, Map<String, BoneAnimation> bones,
                        KeyframeMarkers markers) {
    public Animation {
        if (!Double.isFinite(length) || length < 0) throw new IllegalArgumentException(name);
    }

    public record Sound(double time, String effect) {}
    public record Particle(double time, String effect, String locator, String script) {}
    public record Instruction(double time, String instructions) {}
    public record KeyframeMarkers(List<Sound> sounds, List<Particle> particles, List<Instruction> instructions) {}

    public enum Loop { ONCE, LOOP, HOLD }

    public record Handle(double tx, double ty, double tz, double x, double y, double z) {
        static final Handle ZERO = new Handle(0, 0, 0, 0, 0, 0);
        double time(int axis) { return axis == 0 ? tx : axis == 1 ? ty : tz; }
        double value(int axis) { return axis == 0 ? x : axis == 1 ? y : z; }
    }

    public record Keyframe(double time, MathValue x, MathValue y, MathValue z, EasingType easing, Double arg,
                           Handle left, Handle right) {
        boolean numeric() { return x instanceof Constant && y instanceof Constant && z instanceof Constant; }

        private static double cubic(double t, double a, double b, double c, double d) {
            double u = 1 - t;
            return u * u * (u * a + 3 * t * b) + t * t * (3 * u * c + t * d);
        }

        // Blockbench 的手柄是相对本帧的秒数和值偏移，时间曲线逐轴独立
        Vector3d bezier(Keyframe end, double fraction, Vector3d a, Vector3d b) {
            if (fraction <= 0) return a;
            double span = end.time - time;
            for (int axis = 0; axis < 3; axis++) {
                double x1 = Math.clamp(right.time(axis) / span, 0, 1);
                double x2 = Math.clamp(1 + end.left.time(axis) / span, 0, 1);
                double lo = 0, hi = 1;
                for (int n = 0; n < 32; n++) {
                    double mid = (lo + hi) * 0.5;
                    if (cubic(mid, 0, x1, x2, 1) < fraction) lo = mid;
                    else hi = mid;
                }
                double y0 = a.get(axis), y3 = b.get(axis);
                a.setComponent(axis, cubic((lo + hi) * 0.5, y0, y0 + right.value(axis),
                        y3 + end.left.value(axis), y3));
            }
            return a;
        }

        Vector3d value(AnimationState state) {
            return new Vector3d(x.get(state), y.get(state), z.get(state));
        }
    }

    public record BoneAnimation(List<Keyframe> rotation, List<Keyframe> position, List<Keyframe> scale, boolean loop) {
        // 吸收 JSON 秒数在容差边界上的浮点舍入误差
        private static final double SNAP_SECONDS = 1.0 / 1200 + 1e-12;

        public Transform sample(AnimationState state) {
            return new Transform(sample(rotation, state, 0), sample(position, state, 0), sample(scale, state, 1));
        }

        public Transform render(AnimationState state, Transform from, Transform to, double alpha) {
            return new Transform(render(rotation, state, from.rotation, to.rotation, alpha),
                    render(position, state, from.position, to.position, alpha),
                    render(scale, state, from.scale, to.scale, alpha));
        }

        private Vector3d render(List<Keyframe> frames, AnimationState state, Vector3d from, Vector3d to, double alpha) {
            if (frames.isEmpty()) return to;
            for (var frame : frames)
                if (!frame.numeric()) return from.lerp(to, alpha, new Vector3d());
            return sample(frames, state, 0);
        }

        // 样条由相邻两帧决定，其他缓动使用目标帧的类型
        private Vector3d sample(List<Keyframe> frames, AnimationState state, double fallback) {
            if (frames.isEmpty()) return new Vector3d(fallback);
            for (int i = 0; i < frames.size(); i++) {
                var end = frames.get(i);
                if (end.time <= state.seconds()) continue;
                if (i == 0) return end.value(state);
                var start = frames.get(i - 1);
                double t = (state.seconds() - start.time) / (end.time - start.time);
                var a = start.value(state);
                var b = end.value(state);
                boolean spline = start.easing == EasingType.CATMULLROM || end.easing == EasingType.CATMULLROM;
                boolean bezier = start.easing == EasingType.BEZIER || end.easing == EasingType.BEZIER;
                if (spline || bezier) {
                    // 与 Blockbench 时间轴的关键帧吸附容差一致
                    if (state.seconds() - start.time <= SNAP_SECONDS) return a;
                    if (end.time - state.seconds() <= SNAP_SECONDS) return b;
                }
                if (!spline) {
                    if (bezier) return start.bezier(end, t, a, b);
                    return a.lerp(b, end.easing.buildTransformer(end.arg).applyAsDouble(t));
                }

                // 循环接缝处跳过重复的首尾帧，取倒数第二帧和第二帧作控制点
                int count = frames.size();
                boolean wrap = loop && count >= 3;
                int prevIndex = i > 1 ? i - 2 : wrap ? count - 2 : -1;
                int nextIndex = i + 1 < count ? i + 1 : wrap ? 1 : -1;
                var prev = prevIndex < 0 ? a : frames.get(prevIndex).value(state);
                var next = nextIndex < 0 ? b : frames.get(nextIndex).value(state);
                for (int axis = 0; axis < 3; axis++)
                    a.setComponent(axis, EasingType.CatmullRomEasing.getPointOnSpline(
                            t, prev.get(axis), a.get(axis), b.get(axis), next.get(axis)));
                return a;
            }
            return frames.getLast().value(state);
        }
    }

    public record Transform(Vector3d rotation, Vector3d position, Vector3d scale) {}
}
