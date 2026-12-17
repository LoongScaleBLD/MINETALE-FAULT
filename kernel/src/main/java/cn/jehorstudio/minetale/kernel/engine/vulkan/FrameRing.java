package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.util.Optional;
import java.util.function.Consumer;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.VK13.*;

/** 每个录制槽独占命令池、描述符池、传输页和查询池。 */
public final class FrameRing implements AutoCloseable {
    private final FrameSlot[] slots = new FrameSlot[2];
    private int cursor;

    public FrameRing(VulkanDevice device) {
        slots[0] = new FrameSlot(device);
        try {
            slots[1] = new FrameSlot(device);
        } catch (Throwable error) {
            slots[0].close();
            throw error;
        }
    }

    public Optional<FrameSlot> tryAcquire(long completed) {
        var slot = slots[cursor];
        if (slot.recording || slot.serial > completed) return Optional.empty();
        slot.reset();
        slot.recording = true;
        return Optional.of(slot);
    }

    public void submitted(FrameSlot slot, long serial) {
        slot.serial = serial;
        slot.recording = false;
        slot.diagnostics.submitted(serial);
        cursor = (cursor + 1) % slots.length;
    }

    public long oldest() { return slots[cursor].serial; }

    public void poll(long completed, Consumer<FrameDiagnostics.FrameReport> reports) {
        for (int i = 0; i < slots.length; ++i) {
            var slot = slots[(cursor + i) % slots.length];
            slot.diagnostics.poll(completed).ifPresent(reports);
        }
    }

    public void cancel(FrameSlot slot) {
        slot.diagnostics.cancel();
        slot.recording = false;
    }

    @Override
    public void close() {
        for (var slot : slots) slot.close();
    }

    public static final class FrameSlot implements AutoCloseable {
        private final VkDevice device;
        private final long pool;
        final VkCommandBuffer command;
        final DescriptorArena descriptors;
        public final TransferArena transfers;
        public final FrameDiagnostics diagnostics;
        private long serial;
        private boolean recording;

        private FrameSlot(VulkanDevice owner) {
            device = owner.handle();
            try (var stack = MemoryStack.stackPush()) {
                var create = VkCommandPoolCreateInfo.calloc(stack).sType$Default()
                        .queueFamilyIndex(owner.queue().family()).flags(VK_COMMAND_POOL_CREATE_TRANSIENT_BIT);
                var out = stack.mallocLong(1);
                check(vkCreateCommandPool(device, create, null, out), "vkCreateCommandPool");
                pool = out.get(0);
                try {
                    var alloc = VkCommandBufferAllocateInfo.calloc(stack).sType$Default().commandPool(pool)
                            .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY).commandBufferCount(1);
                    var p = stack.mallocPointer(1);
                    check(vkAllocateCommandBuffers(device, alloc, p), "vkAllocateCommandBuffers");
                    command = new VkCommandBuffer(p.get(0), device);
                    descriptors = new DescriptorArena(device);
                    transfers = new TransferArena(owner.memory());
                    diagnostics = new FrameDiagnostics(owner, transfers);
                } catch (Throwable error) {
                    vkDestroyCommandPool(device, pool, null);
                    throw error;
                }
            }
        }

        private void reset() {
            check(vkResetCommandPool(device, pool, 0), "vkResetCommandPool");
            descriptors.reset();
            transfers.reset();
        }

        @Override
        public void close() {
            vkDestroyCommandPool(device, pool, null);
            descriptors.close();
            transfers.close();
            diagnostics.close();
        }
    }
}
