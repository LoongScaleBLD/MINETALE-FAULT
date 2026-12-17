package cn.jehorstudio.minetale.kernel.lib.resource.animation.math;

import java.util.Map;

/** 每个播放实例独立保存表达式变量。 */
public record AnimationState(double seconds, double delta, double lifetime, Map<String, Double> variables) {
    public double query(String key) {
        return switch (key) {
            case "query.anim_time" -> seconds;
            case "query.life_time" -> lifetime;
            case "query.delta_time" -> delta;
            default -> 0;
        };
    }

    public static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    public static double lerpYaw(double t, double a, double b) {
        a = wrapDegrees(a);
        b = wrapDegrees(b);
        double diff = a - b;
        if (Math.abs(diff) > 180) b = a + Math.copySign(360 - Math.abs(diff), diff);
        return lerp(t, a, b);
    }

    private static double wrapDegrees(double angle) {
        angle %= 360;
        return angle >= 180 ? angle - 360 : angle < -180 ? angle + 360 : angle;
    }
}
