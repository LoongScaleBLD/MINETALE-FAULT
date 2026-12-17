package cn.jehorstudio.minetale.kernel.engine.render.vk;

import java.util.Set;
import java.util.function.BiConsumer;

/** 仅显式请求的诊断点执行复制。回读结果交付后归调用者所有。 */
public record CaptureRequest(Set<String> points, BiConsumer<String, byte[]> consumer) {
    public static final CaptureRequest NONE = new CaptureRequest(Set.of(), (name, bytes) -> {});
    public CaptureRequest { points = Set.copyOf(points); }
}
