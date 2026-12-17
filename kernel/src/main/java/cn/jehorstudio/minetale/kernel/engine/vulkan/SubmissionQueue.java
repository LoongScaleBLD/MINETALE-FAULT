package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.time.Duration;
import java.util.Collection;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.VK13.*;

/** 单队列按提交顺序递增时间线*/
public final class SubmissionQueue implements AutoCloseable {
    public record RecordedFrame(VkCommandBuffer command, Collection<GpuMemory.GpuResource> resources) {}
    public record ExternalSync(long waitSemaphore, long signalSemaphore) {
        public static final ExternalSync NONE = new ExternalSync(0, 0);
    }
    public enum WaitResult { COMPLETE, TIMEOUT }

    private final VkDevice device;
    private final int family;
    private final VkQueue queue;
    private final long timeline;
    private long serial;

    SubmissionQueue(VkDevice device, int family) {
        this.device = device;
        this.family = family;
        try (var stack = MemoryStack.stackPush()) {
            var ptr = stack.mallocPointer(1);
            vkGetDeviceQueue(device, family, 0, ptr);
            queue = new VkQueue(ptr.get(0), device);
            var type = VkSemaphoreTypeCreateInfo.calloc(stack).sType$Default().semaphoreType(VK_SEMAPHORE_TYPE_TIMELINE);
            var info = VkSemaphoreCreateInfo.calloc(stack).sType$Default().pNext(type);
            var out = stack.mallocLong(1);
            check(vkCreateSemaphore(device, info, null, out), "vkCreateSemaphore");
            timeline = out.get(0);
        }
    }

    public int family() { return family; }
    public long lastSubmitted() { return serial; }

    public long submit(RecordedFrame frame, ExternalSync sync) {
        try (var stack = MemoryStack.stackPush()) {
            var cmd = VkCommandBufferSubmitInfo.calloc(1, stack).sType$Default().commandBuffer(frame.command);
            var signal = VkSemaphoreSubmitInfo.calloc(sync.signalSemaphore == 0 ? 1 : 2, stack);
            signal.get(0).sType$Default().semaphore(timeline).value(serial + 1).stageMask(VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT);
            if (sync.signalSemaphore != 0) {
                signal.get(1).sType$Default().semaphore(sync.signalSemaphore).stageMask(VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT);
            }
            var submit = VkSubmitInfo2.calloc(1, stack).sType$Default().pCommandBufferInfos(cmd).pSignalSemaphoreInfos(signal);
            if (sync.waitSemaphore != 0) {
                var wait = VkSemaphoreSubmitInfo.calloc(1, stack).sType$Default().semaphore(sync.waitSemaphore)
                        .stageMask(VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT);
                submit.pWaitSemaphoreInfos(wait);
            }
            check(vkQueueSubmit2(queue, submit, VK_NULL_HANDLE), "vkQueueSubmit2");
            ++serial;
            for (var resource : frame.resources) resource.lastUse = serial;
            return serial;
        }
    }

    public long completed() {
        try (var stack = MemoryStack.stackPush()) {
            var value = stack.mallocLong(1);
            check(vkGetSemaphoreCounterValue(device, timeline, value), "vkGetSemaphoreCounterValue");
            return value.get(0);
        }
    }

    public WaitResult await(long value, Duration timeout) {
        int status = waitTimeline(value, timeout);
        if (status == VK_TIMEOUT) return WaitResult.TIMEOUT;
        check(status, "vkWaitSemaphores");
        return WaitResult.COMPLETE;
    }

    /** 只在停止提交后调用。返回时才能拆除帧槽，超时信息留给调用方在清理时报告 */
    public int awaitForClose(Duration timeout) {
        int status = waitTimeline(serial, timeout);
        if (status == VK_SUCCESS || status == VK_ERROR_DEVICE_LOST) return status;
        // 超时或其他等待错误都不能证明命令已执行完毕
        int idle = waitIdleForClose();
        return idle == VK_ERROR_DEVICE_LOST ? idle : status;
    }

    public static void checkClose(int status) {
        if (status == VK_TIMEOUT) throw new IllegalStateException("等待渲染队列超时，已等待设备空闲");
        if (status == VK_ERROR_DEVICE_LOST) throw new IllegalStateException("关闭渲染队列时设备丢失 (VK_ERROR_DEVICE_LOST)");
        check(status, "关闭渲染队列");
    }

    int waitIdleForClose() {
        int status = vkDeviceWaitIdle(device);
        if (status != VK_ERROR_DEVICE_LOST) check(status, "vkDeviceWaitIdle");
        return status;
    }

    private int waitTimeline(long value, Duration timeout) {
        try (var stack = MemoryStack.stackPush()) {
            var wait = VkSemaphoreWaitInfo.calloc(stack).sType$Default().semaphoreCount(1)
                    .pSemaphores(stack.longs(timeline)).pValues(stack.longs(value));
            return vkWaitSemaphores(device, wait, timeout.toNanos());
        }
    }

    public SemaphorePair binaryPair(int type) {
        return new SemaphorePair(device, type);
    }

    public static final class SemaphorePair implements AutoCloseable {
        private final VkDevice device;
        private final int type;
        private final long ready, released;

        private SemaphorePair(VkDevice device, int type) {
            this.device = device;
            this.type = type;
            try (var stack = MemoryStack.stackPush()) {
                var export = VkExportSemaphoreCreateInfo.calloc(stack).sType$Default().handleTypes(type);
                var info = VkSemaphoreCreateInfo.calloc(stack).sType$Default().pNext(export);
                var out = stack.mallocLong(1);
                check(vkCreateSemaphore(device, info, null, out), "vkCreateSemaphore");
                ready = out.get(0);
                try {
                    check(vkCreateSemaphore(device, info, null, out), "vkCreateSemaphore");
                    released = out.get(0);
                } catch (Throwable error) {
                    vkDestroySemaphore(device, ready, null);
                    throw error;
                }
            }
        }

        public ExternalSync sync(boolean first) { return new ExternalSync(first ? 0 : released, ready); }
        public long exportReady() { return export(ready); }
        public long exportReleased() { return export(released); }

        private long export(long semaphore) {
            try (var stack = MemoryStack.stackPush()) {
                if (type == VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_OPAQUE_FD_BIT) {
                    var info = VkSemaphoreGetFdInfoKHR.calloc(stack).sType$Default().semaphore(semaphore).handleType(type);
                    var fd = stack.mallocInt(1);
                    check(KHRExternalSemaphoreFd.vkGetSemaphoreFdKHR(device, info, fd), "vkGetSemaphoreFdKHR");
                    return fd.get(0);
                }
                var info = VkSemaphoreGetWin32HandleInfoKHR.calloc(stack).sType$Default().semaphore(semaphore).handleType(type);
                var out = stack.mallocPointer(1);
                check(KHRExternalSemaphoreWin32.vkGetSemaphoreWin32HandleKHR(device, info, out), "vkGetSemaphoreWin32HandleKHR");
                return out.get(0);
            }
        }

        @Override
        public void close() {
            vkDestroySemaphore(device, released, null);
            vkDestroySemaphore(device, ready, null);
        }
    }

    @Override
    public void close() { vkDestroySemaphore(device, timeline, null); }
}
