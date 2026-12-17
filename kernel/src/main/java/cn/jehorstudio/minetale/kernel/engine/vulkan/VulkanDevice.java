package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.DeviceQuery.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.VK13.*;

public final class VulkanDevice implements AutoCloseable {
    private final VkDevice handle;
    private final DeviceCaps caps;
    private final GpuMemory memory;
    private final SubmissionQueue queue;
    private final PipelineLibrary pipelines;
    private final boolean debug;

    private VulkanDevice(VkDevice device, DeviceCreatePlan plan, DeviceCaps caps) {
        handle = device;
        this.caps = caps;
        debug = plan.physical().instance().debug();
        memory = new GpuMemory(handle, plan.features().bufferDeviceAddress());
        try {
            queue = new SubmissionQueue(handle, plan.queues().getFirst().family());
        } catch (Throwable error) {
            memory.close();
            throw error;
        }
        pipelines = new PipelineLibrary(handle);
    }

    public static VulkanDevice open(DeviceCreatePlan plan) {
        try (var stack = MemoryStack.stackPush()) {
            var caps = new DeviceQuery().inspect(plan.physical());
            var queues = VkDeviceQueueCreateInfo.calloc(plan.queues().size(), stack);
            for (int i = 0; i < queues.capacity(); ++i) {
                var req = plan.queues().get(i);
                queues.get(i).sType$Default().queueFamilyIndex(req.family()).pQueuePriorities(stack.floats(req.priority()));
            }
            var features = plan.features();
            var f13 = VkPhysicalDeviceVulkan13Features.calloc(stack).sType$Default()
                    .dynamicRendering(features.dynamicRendering()).synchronization2(features.synchronization2());
            var f12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default()
                    .timelineSemaphore(features.timelineSemaphore()).bufferDeviceAddress(features.bufferDeviceAddress())
                    .pNext(f13.address());
            if (features.rayQuery()) f13.pNext(VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack)
                    .sType$Default().rayQuery(true).address());
            if (features.accelerationStructure()) f13.pNext(VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack)
                    .sType$Default().accelerationStructure(true).pNext(f13.pNext()).address());
            var core = VkPhysicalDeviceFeatures.calloc(stack).imageCubeArray(features.imageCubeArray())
                    .shaderStorageImageExtendedFormats(features.extendedStorageFormats());
            var info = VkDeviceCreateInfo.calloc(stack).sType$Default().pNext(f12.address()).pEnabledFeatures(core)
                    .pQueueCreateInfos(queues);
            if (!plan.extensions().isEmpty()) {
                var names = stack.mallocPointer(plan.extensions().size());
                for (var name : plan.extensions()) names.put(stack.UTF8(name));
                info.ppEnabledExtensionNames(names.flip());
            }
            var out = stack.mallocPointer(1);
            check(vkCreateDevice(plan.physical().handle(), info, null, out), "vkCreateDevice");
            var device = new VkDevice(out.get(0), plan.physical().handle(), info);
            try {
                return new VulkanDevice(device, plan, caps);
            } catch (Throwable error) {
                vkDestroyDevice(device, null);
                throw error;
            }
        }
    }

    public DeviceCaps caps() { return caps; }
    public GpuMemory memory() { return memory; }
    public SubmissionQueue queue() { return queue; }
    public PipelineLibrary pipelines() { return pipelines; }
    VkDevice handle() { return handle; }
    boolean debug() { return debug; }

    @Override
    public void close() {
        int status = queue.waitIdleForClose();
        pipelines.close();
        queue.close();
        memory.close();
        vkDestroyDevice(handle, null);
        check(status, "vkDeviceWaitIdle");
    }
}
