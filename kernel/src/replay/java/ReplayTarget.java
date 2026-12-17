import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;
import cn.jehorstudio.minetale.kernel.engine.render.display.FrameId;
import cn.jehorstudio.minetale.kernel.engine.render.vk.OutputPool;
import cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory;
import cn.jehorstudio.minetale.kernel.engine.vulkan.SubmissionQueue;
import cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanDevice;

import java.util.Optional;

import static org.lwjgl.vulkan.VK13.*;

/** 离线回放专用的输出，生产包不包含此类 */
final class ReplayTarget implements OutputPool {
    private final int format;
    private GpuMemory memory;
    private final GpuMemory.ImageView[] colors = new GpuMemory.ImageView[2];
    private Extent configured;
    private long sequence, generation;
    private int cursor;

    ReplayTarget(int format) { this.format = format; }

    @Override
    public void configure(VulkanDevice device, Extent extent) {
        if (extent.equals(configured)) return;
        if (configured != null) close();
        memory = device.memory();
        configured = extent;
        generation++;
        if (extent.empty()) return;
        for (int i = 0; i < colors.length; i++) {
            colors[i] = memory.view(memory.allocate(GpuMemory.ImageDesc.color(format, extent.width(), extent.height(),
                    VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)));
        }
    }

    @Override
    public Optional<OutputLease> tryAcquire() {
        return Optional.of(new OutputLease(new FrameId(generation, ++sequence, cursor), colors[cursor], SubmissionQueue.ExternalSync.NONE));
    }

    @Override public void publish(OutputLease lease, long serial) { cursor = (cursor + 1) % colors.length; }
    @Override public void cancel(OutputLease lease) {}
    @Override public void collect(long completed) {}
    @Override public void close() {
        for (int i = 0; i < colors.length; ++i) {
            if (colors[i] != null) memory.retire(colors[i].image());
            colors[i] = null;
        }
    }
}
