package cn.jehorstudio.minetale.kernel.engine.render.display;

import java.util.Optional;

import static cn.jehorstudio.minetale.kernel.engine.render.display.DisplayTarget.DeviceId;

public final class GpuCompatibilityException extends RuntimeException {
    public enum CheckStage { HOST, IDENTITY, DEVICE, FORMAT, EXPORT, IMPORT }
    public record CompatibilityFailure(Optional<DeviceId> requested, CheckStage stage,
                                       String requirement, String expected, String actual) {}
    private final CompatibilityFailure failure;

    public GpuCompatibilityException(DeviceId requested, CheckStage stage, String requirement, Object expected, Object actual) {
        super("GPU 兼容性检查失败 [" + stage + "] " + requirement + "，要求 " + expected + "，实际 " + actual,
                actual instanceof Throwable t ? t : null);
        failure = new CompatibilityFailure(Optional.ofNullable(requested), stage, requirement,
                String.valueOf(expected), String.valueOf(actual));
    }

    public CompatibilityFailure failure() { return failure; }
}
