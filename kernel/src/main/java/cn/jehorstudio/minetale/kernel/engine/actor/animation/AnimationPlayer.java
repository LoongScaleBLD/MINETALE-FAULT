package cn.jehorstudio.minetale.kernel.engine.actor.animation;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.Animation;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxModel;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxPose;
import java.util.HashMap;
import java.util.Map;

import static cn.jehorstudio.minetale.kernel.lib.resource.animation.Animation.*;

public final class AnimationPlayer {
    private final Map<String, Double> variables = new HashMap<>();
    private Animation clip;
    private double time;
    private double lifetime;
    private double speed = 1;
    private boolean paused;
    private boolean finished;
    private Binding visual, collision;
    private Snapshot snapshot;
    private BoxPose collisionPose;

    public void play(Animation animation, double start, BoxModel model, BoxModel hitbox) {
        checkFinite(start);
        clip = animation;
        visual = new Binding(model, clip);
        collision = hitbox == null ? null : new Binding(hitbox, clip);
        variables.clear();
        paused = false;
        seek(start);
    }

    public void clear() {
        clip = null;
        snapshot = null;
        visual = collision = null;
        collisionPose = null;
        variables.clear();
        paused = finished = false;
        time = 0;
    }

    public void pause() { paused = true; }
    public void resume() { paused = false; }
    public boolean finished() { return finished; }
    public double time() { return time; }
    public BoxModel.State snapshot() { return snapshot; }
    public BoxPose collisionPose() { return collisionPose; }

    private static void checkFinite(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("动画时间或速度必须为有限数");
    }

    public void speed(double value) {
        checkFinite(value);
        speed = value;
    }

    public void seek(double seconds) {
        checkFinite(seconds);
        if (clip == null) return;
        finished = false;
        time = normalize(clip, seconds);
        sample(0, new Object(), 0);
    }

    private static double normalize(Animation clip, double seconds) {
        if (clip.loop() != Loop.LOOP || clip.length() == 0)
            return Math.clamp(seconds, 0, clip.length());
        double remainder = seconds % clip.length();
        return remainder < 0 ? remainder + clip.length() : remainder;
    }

    public void advance(double delta) {
        if (delta <= 0) return;
        lifetime += delta;
        if (clip == null || paused || finished || speed == 0) return;
        double next = time + delta * speed;
        checkFinite(next);
        boolean crossed = speed > 0 ? next >= clip.length() : next <= 0;
        if (crossed && clip.loop() != Loop.LOOP) {
            finished = true;
            if (clip.loop() == Loop.ONCE) {
                snapshot = null;
                collisionPose = null;
                time = 0;
                return;
            }
        }
        time = normalize(clip, next);
        sample(delta, snapshot.sequence, snapshot.elapsed + delta * speed);
    }

    private void sample(double delta, Object sequence, double elapsed) {
        var state = new AnimationState(time, delta, lifetime, variables);
        var transforms = new Transform[clip.bones().size()];
        int i = 0;
        for (var track : clip.bones().values()) transforms[i++] = track.sample(state);
        snapshot = new Snapshot(clip, visual, sequence, time, elapsed, transforms, visual.apply(transforms));
        collisionPose = collision == null ? null : collision.apply(transforms);
    }

    // 两套模型各自按名称建立索引，未匹配的骨骼保留初始局部姿态并继承父变换
    private record Binding(BoxModel base, int[] indices) {
        Binding(BoxModel model, Animation clip) {
            this(model, clip.bones().keySet().stream().mapToInt(model::boneIndex).toArray());
        }

        BoxPose apply(Transform[] transforms) {
            var pose = new BoxPose(base);
            for (int i = 0; i < indices.length; i++) {
                if (indices[i] < 0) continue;
                var t = transforms[i];
                pose.setBoneAnimation(indices[i], t.position(), t.rotation(), t.scale());
            }
            pose.update();
            return pose;
        }
    }

    private record Snapshot(Animation clip, Binding visual, Object sequence, double time, double elapsed,
                            Transform[] transforms, BoxPose pose) implements BoxModel.State {
        @Override public BoxModel model() { return visual.base; }

        @Override
        public BoxPose poseFrom(BoxModel.State previous, double alpha) {
            if (previous == this || alpha >= 1 || !(previous instanceof Snapshot from)
                    || sequence != from.sequence) return pose;
            if (alpha <= 0) return from.pose;
            double seconds = normalize(clip, from.time + (elapsed - from.elapsed) * alpha);
            var state = new AnimationState(seconds, 0, 0, Map.of());
            var result = new Transform[transforms.length];
            int i = 0;
            for (var track : clip.bones().values()) {
                result[i] = track.render(state, from.transforms[i], transforms[i], alpha);
                i++;
            }
            return visual.apply(result);
        }
    }
}
