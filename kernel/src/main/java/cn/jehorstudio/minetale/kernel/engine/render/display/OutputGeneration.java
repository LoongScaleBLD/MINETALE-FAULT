package cn.jehorstudio.minetale.kernel.engine.render.display;

import java.util.List;

import static cn.jehorstudio.minetale.kernel.engine.render.display.DisplayTarget.Tiling;

public record OutputGeneration(long generation, Extent extent, List<SharedSlot> slots) implements AutoCloseable {
    public OutputGeneration { slots = List.copyOf(slots); }

    public record SharedImageInfo(ExternalHandle memory, long bytes, Extent extent, Tiling tiling) {}
    public record SharedSlot(int index, SharedImageInfo image, ExternalHandle ready, ExternalHandle released) implements AutoCloseable {
        @Override
        public void close() {
            try (var memory = image.memory; var r = ready; var done = released) {
                // 仅未完成移交的句柄需要关闭
            }
        }
    }

    @Override public void close() { slots.forEach(SharedSlot::close); }
}
