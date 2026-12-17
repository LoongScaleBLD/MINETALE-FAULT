package cn.jehorstudio.minetale.kernel.engine.render.display;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** UUID 按驱动返回的 16 字节原始顺序构造
 * <p>Implementation指定唯一目标设备 */
public record DisplayTarget(DeviceId device, UUID driverUuid, ShareContract sharing) {
    public DisplayTarget {
        Objects.requireNonNull(device);
        Objects.requireNonNull(driverUuid);
        Objects.requireNonNull(sharing);
    }

    public record DeviceId(UUID deviceUuid) {
        public DeviceId { Objects.requireNonNull(deviceUuid); }
    }

    public enum HandleKind { OPAQUE_WIN32, OPAQUE_FD }
    public enum Tiling { OPTIMAL, LINEAR }
    public record ShareContract(HandleKind kind, Set<Tiling> rgba8Tilings, boolean memoryImport, boolean binarySemaphoreImport) {
        public ShareContract {
            Objects.requireNonNull(kind);
            rgba8Tilings = Set.copyOf(rgba8Tilings);
        }
    }
}
