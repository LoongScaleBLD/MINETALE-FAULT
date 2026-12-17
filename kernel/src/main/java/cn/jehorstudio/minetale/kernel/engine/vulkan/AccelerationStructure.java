package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK13.*;

/** 一个几何流的设备端加速结构。底层缓冲区同时承载屏障、时间线和原生句柄的生命周期。 */
public final class AccelerationStructure {
    final Buffer storage;
    final AccelerationStructure[] bottoms;
    final long handle;
    private final int geometry, capacity;
    private final long address, scratchBytes;
    private final int alignment;

    public AccelerationStructure(VulkanDevice device, int geometry, int capacity, AccelerationStructure... bottoms) {
        if (capacity < 1 || (geometry == VK_GEOMETRY_TYPE_INSTANCES_KHR) != (bottoms.length != 0)) {
            throw new IllegalArgumentException("无效的加速结构容量或层级");
        }
        for (var bottom : bottoms) {
            if (bottom.bottoms.length != 0 || bottom.storage.retired) throw new IllegalArgumentException("TLAS 引用无效的 BLAS");
        }
        this.geometry = geometry;
        this.capacity = capacity;
        this.bottoms = bottoms.clone();
        alignment = device.caps().scratchAlignment();
        try (var stack = MemoryStack.stackPush()) {
            var info = info(stack, 0);
            var sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).sType$Default();
            vkGetAccelerationStructureBuildSizesKHR(device.handle(), VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR,
                    info.get(0), stack.ints(capacity), sizes);
            scratchBytes = Math.max(sizes.buildScratchSize(), sizes.updateScratchSize());
            storage = device.memory().allocate(new BufferDesc(sizes.accelerationStructureSize(),
                    VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT));
            try {
                var create = VkAccelerationStructureCreateInfoKHR.calloc(stack).sType$Default().type(info.type())
                        .buffer(storage.handle).size(storage.desc.bytes());
                var out = stack.mallocLong(1);
                check(vkCreateAccelerationStructureKHR(device.handle(), create, null, out), "vkCreateAccelerationStructureKHR");
                handle = out.get(0);
                storage.structure = this;
                address = vkGetAccelerationStructureDeviceAddressKHR(device.handle(),
                        VkAccelerationStructureDeviceAddressInfoKHR.calloc(stack).sType$Default().accelerationStructure(handle));
            } catch (Throwable error) {
                device.memory().retire(storage);
                throw error;
            }
        }
    }

    private VkAccelerationStructureBuildGeometryInfoKHR.Buffer info(MemoryStack stack, long input) {
        var data = VkAccelerationStructureGeometryKHR.calloc(1, stack).sType$Default().geometryType(geometry);
        switch (geometry) {
            case VK_GEOMETRY_TYPE_AABBS_KHR -> data.geometry().aabbs().sType$Default().stride(24).data().deviceAddress(input);
            case VK_GEOMETRY_TYPE_INSTANCES_KHR -> data.geometry().instances().sType$Default().data().deviceAddress(input);
            default -> throw new IllegalArgumentException("未知几何类型");
        }
        return VkAccelerationStructureBuildGeometryInfoKHR.calloc(1, stack).sType$Default()
                .type(bottoms.length == 0 ? VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR : VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR)
                .flags(VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR |
                        (bottoms.length == 0 ? 0 : VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_UPDATE_BIT_KHR)).geometryCount(1).pGeometries(data);
    }

    long inputBytes(int count) {
        return (long) count * switch (geometry) {
            case VK_GEOMETRY_TYPE_AABBS_KHR -> 24;
            case VK_GEOMETRY_TYPE_INSTANCES_KHR -> 64;
            default -> throw new IllegalStateException();
        };
    }

    public int capacity() { return capacity; }
    public long address() { return address; }
    public long scratchCapacity() { return scratchBytes + alignment - 1; }
    public void retire(GpuMemory memory) { memory.retire(storage); }

    void record(VkCommandBuffer cmd, FramePlan.Build build) {
        try (var stack = MemoryStack.stackPush()) {
            var info = info(stack, build.input().address(cmd.getDevice())).dstAccelerationStructure(handle)
                    .mode(build.update() ? VK_BUILD_ACCELERATION_STRUCTURE_MODE_UPDATE_KHR : VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR);
            if (build.update()) info.srcAccelerationStructure(handle);
            long base = build.scratch().address(cmd.getDevice());
            info.scratchData().deviceAddress((base + alignment - 1) & -((long) alignment));
            var range = VkAccelerationStructureBuildRangeInfoKHR.calloc(stack).primitiveCount(build.count());
            vkCmdBuildAccelerationStructuresKHR(cmd, info, stack.pointers(range.address()));
        }
    }

    void destroy(VkDevice device) { vkDestroyAccelerationStructureKHR(device, handle, null); }
}
