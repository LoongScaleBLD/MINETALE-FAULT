package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;
import cn.jehorstudio.minetale.kernel.engine.render.display.FrameId;
import cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.ImageView;
import cn.jehorstudio.minetale.kernel.engine.vulkan.SubmissionQueue.ExternalSync;
import cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanDevice;

import java.util.Optional;

public interface OutputPool extends AutoCloseable {
    record OutputLease(FrameId id, ImageView color, ExternalSync sync) {}

    void configure(VulkanDevice device, Extent extent);
    Optional<OutputLease> tryAcquire();
    void publish(OutputLease lease, long serial);
    void cancel(OutputLease lease);
    void collect(long completed);
    @Override void close();
}
