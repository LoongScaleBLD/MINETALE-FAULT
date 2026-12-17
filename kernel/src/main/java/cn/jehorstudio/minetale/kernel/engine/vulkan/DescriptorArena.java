package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.util.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.VK13.*;

/** 描述符集随帧槽回收，已被命令引用的集合只读 */
public final class DescriptorArena implements AutoCloseable {
    private static final int[] TYPES = {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,
            VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,
            KHRAccelerationStructure.VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR};
    private final VkDevice device;
    private final List<Long> pools = new ArrayList<>();
    private final Map<Key, BoundSets> cache = new HashMap<>();
    private int index;
    private record Key(PipelineLayout layout, List<Bindings.Entry> entries) {}
    public record BoundSets(long[] sets) {}

    DescriptorArena(VkDevice device) { this.device = device; }

    private long pool() {
        if (index == pools.size()) {
            try (var stack = MemoryStack.stackPush()) {
                int count = device.getCapabilities().VK_KHR_acceleration_structure ? TYPES.length : TYPES.length - 1;
                var sizes = VkDescriptorPoolSize.calloc(count, stack);
                for (int i = 0; i < count; ++i) sizes.get(i).type(TYPES[i]).descriptorCount(512);
                var info = VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(256).pPoolSizes(sizes);
                var out = stack.mallocLong(1);
                check(vkCreateDescriptorPool(device, info, null, out), "vkCreateDescriptorPool");
                pools.add(out.get(0));
            }
        }
        return pools.get(index);
    }

    public BoundSets resolve(PipelineLayout layout, Bindings bindings) {
        var items = bindings.entries();
        var key = new Key(layout, items);
        var cached = cache.get(key);
        if (cached != null) return cached;
        try (var stack = MemoryStack.stackPush()) {
            var info = VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool())
                    .pSetLayouts(stack.longs(layout.sets));
            var handles = stack.mallocLong(layout.sets.length);
            int result = vkAllocateDescriptorSets(device, info, handles);
            if (result == VK_ERROR_OUT_OF_POOL_MEMORY || result == VK_ERROR_FRAGMENTED_POOL) {
                ++index;
                result = vkAllocateDescriptorSets(device, info.descriptorPool(pool()), handles);
            }
            check(result, "vkAllocateDescriptorSets");
            var writes = VkWriteDescriptorSet.calloc(items.size(), stack);
            for (int i = 0; i < items.size(); ++i) {
                var entry = items.get(i);
                var slot = entry.binding().key();
                var write = writes.get(i).sType$Default().dstSet(handles.get(slot.set())).dstBinding(slot.binding())
                        .descriptorType(entry.binding().type()).descriptorCount(1);
                if (entry.binding().type() == KHRAccelerationStructure.VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR) {
                    write.pNext(VkWriteDescriptorSetAccelerationStructureKHR.calloc(stack).sType$Default()
                            .pAccelerationStructures(stack.longs(entry.buffer().buffer().structure.handle)));
                } else if (entry.buffer() != null) {
                    var data = entry.buffer();
                    write.pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(data.buffer().handle)
                            .offset(data.offset()).range(data.bytes()));
                } else {
                    write.pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(entry.image().handle())
                            .sampler(entry.sampler() == null ? 0 : entry.sampler().handle).imageLayout(entry.layout()));
                }
            }
            vkUpdateDescriptorSets(device, writes, null);
            var bound = new BoundSets(new long[handles.remaining()]);
            handles.get(bound.sets);
            cache.put(key, bound);
            return bound;
        }
    }

    public void reset() {
        cache.clear();
        for (long pool : pools) check(vkResetDescriptorPool(device, pool, 0), "vkResetDescriptorPool");
        index = 0;
    }

    @Override
    public void close() {
        for (long pool : pools) vkDestroyDescriptorPool(device, pool, null);
    }
}
