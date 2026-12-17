package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.*;
import org.lwjgl.vulkan.*;

import java.util.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.util.vma.Vma.*;
import static org.lwjgl.vulkan.VK13.*;

/** 设备上分配、视图、映射和按最后一次使用序号退役的唯一所有者。 */
public final class GpuMemory implements AutoCloseable {
    public enum Mapping { NONE, UPLOAD, READBACK }
    public record BufferDesc(long bytes, int usage, Mapping mapping) {
        public BufferDesc(long bytes, int usage) { this(bytes, usage, Mapping.NONE); }
        public BufferDesc {
            if (bytes <= 0) throw new IllegalArgumentException("缓冲区大小 " + bytes);
        }
    }

    public record ImageDesc(int format, int width, int height, int depth, int layers, int levels,
                            int viewType, int aspect, int usage) {
        public ImageDesc {
            if (width < 1 || height < 1 || depth < 1 || layers < 1 || levels < 1) {
                throw new IllegalArgumentException("图像尺寸必须为正");
            }
        }
        public static ImageDesc color(int format, int width, int height, int usage) {
            return new ImageDesc(format, width, height, 1, 1, 1, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, usage);
        }
        public int type() { return viewType == VK_IMAGE_VIEW_TYPE_3D ? VK_IMAGE_TYPE_3D : VK_IMAGE_TYPE_2D; }
        public int flags() { return viewType == VK_IMAGE_VIEW_TYPE_CUBE_ARRAY ? VK_IMAGE_CREATE_CUBE_COMPATIBLE_BIT : 0; }
    }

    public record ViewDesc(int firstLevel, int levels) {}
    public record SharedImageDesc(ImageDesc image, int handleType, int tiling) {}
    public record ExportedImage(Image image, long bytes, int handleType) {}
    public record SamplerDesc(int filter, int mipmapMode, int addressMode) {}

    public abstract static sealed class GpuResource permits Buffer, Image, Sampler {
        public final long handle;
        final long allocation;
        final long bytes;
        long lastUse;
        boolean retired;

        GpuResource(long handle, long allocation, long bytes) {
            this.handle = handle;
            this.allocation = allocation;
            this.bytes = bytes;
        }
    }

    public static final class Buffer extends GpuResource {
        public final BufferDesc desc;
        final long mapped;
        AccelerationStructure structure;
        long address(VkDevice device) {
            if (retired || (desc.usage & VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT) == 0) throw new IllegalStateException("缓冲区无设备地址");
            try (var stack = MemoryStack.stackPush()) {
                return vkGetBufferDeviceAddress(device, VkBufferDeviceAddressInfo.calloc(stack).sType$Default().buffer(handle));
            }
        }

        private Buffer(long handle, BufferDesc desc, long allocation, VmaAllocationInfo info) {
            super(handle, allocation, info.size());
            this.desc = desc;
            mapped = info.pMappedData();
        }
        public BufferSlice slice() { return new BufferSlice(this, 0, desc.bytes); }
        public BufferSlice slice(long offset, long bytes) { return new BufferSlice(this, offset, bytes); }
    }

    public record BufferSlice(Buffer buffer, long offset, long bytes) {
        public BufferSlice {
            if (offset < 0 || bytes <= 0 || offset > buffer.desc.bytes - bytes) {
                throw new IllegalArgumentException("缓冲区切片越界 " + offset + " + " + bytes + " / " + buffer.desc.bytes);
            }
        }
    }

    public static final class Image extends GpuResource {
        public final ImageDesc desc;
        private final long dedicated;
        private final Map<ViewDesc, ImageView> views = new HashMap<>();

        private Image(long handle, ImageDesc desc, long allocation, long dedicated, long bytes) {
            super(handle, allocation, bytes);
            this.desc = desc;
            this.dedicated = dedicated;
        }
    }

    public record ImageView(Image image, long handle, int firstLevel, int levels) {
        public int width() { return Math.max(1, image.desc.width >> firstLevel); }
        public int height() { return Math.max(1, image.desc.height >> firstLevel); }
        public int depth() { return Math.max(1, image.desc.depth >> firstLevel); }
        public int format() { return image.desc.format; }
    }

    public static final class Sampler extends GpuResource {
        private Sampler(long handle) { super(handle, 0, 0); }
    }

    private final VkDevice device;
    private final long allocator;
    private final Set<GpuResource> live = new HashSet<>();
    private final List<GpuResource> retiring = new ArrayList<>();
    private long allocated, peak;

    GpuMemory(VkDevice device, boolean deviceAddress) {
        this.device = device;
        try (var stack = MemoryStack.stackPush()) {
            var physical = device.getPhysicalDevice();
            var instance = physical.getInstance();
            var functions = VmaVulkanFunctions.calloc(stack).set(instance, device);
            var create = VmaAllocatorCreateInfo.calloc(stack).instance(instance).physicalDevice(physical)
                    .device(device).pVulkanFunctions(functions).vulkanApiVersion(VK_API_VERSION_1_3);
            if (deviceAddress) create.flags(VMA_ALLOCATOR_CREATE_BUFFER_DEVICE_ADDRESS_BIT);
            var out = stack.mallocPointer(1);
            check(vmaCreateAllocator(create, out), "vmaCreateAllocator");
            allocator = out.get(0);
        }
    }

    private <T extends GpuResource> T own(T resource) {
        live.add(resource);
        allocated += resource.bytes;
        peak = Math.max(allocated, peak);
        return resource;
    }

    public long allocatedBytes() { return allocated; }
    public long peakBytes() { return peak; }

    public Buffer allocate(BufferDesc desc) {
        try (var stack = MemoryStack.stackPush()) {
            var info = VkBufferCreateInfo.calloc(stack).sType$Default().size(desc.bytes)
                    .usage(desc.usage).sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            var allocation = VmaAllocationCreateInfo.calloc(stack).usage(VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            if (desc.mapping != Mapping.NONE) {
                int access = desc.mapping == Mapping.UPLOAD ? VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT
                        : VMA_ALLOCATION_CREATE_HOST_ACCESS_RANDOM_BIT;
                allocation.usage(VMA_MEMORY_USAGE_AUTO_PREFER_HOST).flags(VMA_ALLOCATION_CREATE_MAPPED_BIT | access);
            }
            var buffer = stack.mallocLong(1);
            var ptr = stack.mallocPointer(1);
            var result = VmaAllocationInfo.calloc(stack);
            check(vmaCreateBuffer(allocator, info, allocation, buffer, ptr, result), "vmaCreateBuffer");
            return own(new Buffer(buffer.get(0), desc, ptr.get(0), result));
        }
    }

    private static VkImageCreateInfo imageInfo(MemoryStack stack, ImageDesc desc) {
        var info = VkImageCreateInfo.calloc(stack).sType$Default().imageType(desc.type()).flags(desc.flags())
                .format(desc.format).arrayLayers(desc.layers).mipLevels(desc.levels).samples(VK_SAMPLE_COUNT_1_BIT)
                .tiling(VK_IMAGE_TILING_OPTIMAL).usage(desc.usage).sharingMode(VK_SHARING_MODE_EXCLUSIVE)
                .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
        info.extent().set(desc.width, desc.height, desc.depth);
        return info;
    }

    public Image allocate(ImageDesc desc) {
        try (var stack = MemoryStack.stackPush()) {
            var allocation = VmaAllocationCreateInfo.calloc(stack).usage(VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            var image = stack.mallocLong(1);
            var ptr = stack.mallocPointer(1);
            var result = VmaAllocationInfo.calloc(stack);
            check(vmaCreateImage(allocator, imageInfo(stack, desc), allocation, image, ptr, result), "vmaCreateImage");
            return own(new Image(image.get(0), desc, ptr.get(0), 0, result.size()));
        }
    }

    public ExportedImage allocateShared(SharedImageDesc desc) {
        try (var stack = MemoryStack.stackPush()) {
            var external = VkExternalMemoryImageCreateInfo.calloc(stack).sType$Default().handleTypes(desc.handleType);
            var info = imageInfo(stack, desc.image).tiling(desc.tiling).pNext(external);
            var out = stack.mallocLong(1);
            check(vkCreateImage(device, info, null, out), "vkCreateImage");
            long image = out.get(0);
            long memory = 0;
            try {
                var req = VkMemoryRequirements.calloc(stack);
                vkGetImageMemoryRequirements(device, image, req);
                var props = VkPhysicalDeviceMemoryProperties.calloc(stack);
                vkGetPhysicalDeviceMemoryProperties(device.getPhysicalDevice(), props);
                int type = 0;
                while (type < props.memoryTypeCount() && ((req.memoryTypeBits() & (1 << type)) == 0 ||
                        (props.memoryTypes(type).propertyFlags() & VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT) == 0)) ++type;
                if (type == props.memoryTypeCount()) throw new IllegalStateException("缺少可导出的设备本地内存");
                var dedicated = VkMemoryDedicatedAllocateInfo.calloc(stack).sType$Default().image(image);
                var export = VkExportMemoryAllocateInfo.calloc(stack).sType$Default()
                        .handleTypes(desc.handleType).pNext(dedicated.address());
                var alloc = VkMemoryAllocateInfo.calloc(stack).sType$Default().memoryTypeIndex(type)
                        .allocationSize(req.size()).pNext(export.address());
                check(vkAllocateMemory(device, alloc, null, out), "vkAllocateMemory");
                memory = out.get(0);
                check(vkBindImageMemory(device, image, memory, 0), "vkBindImageMemory");
                var owned = own(new Image(image, desc.image, 0, memory, req.size()));
                return new ExportedImage(owned, req.size(), desc.handleType);
            } catch (Throwable error) {
                vkDestroyImage(device, image, null);
                if (memory != 0) vkFreeMemory(device, memory, null);
                throw error;
            }
        }
    }

    public long export(ExportedImage image) {
        try (var stack = MemoryStack.stackPush()) {
            if (image.handleType == VK_EXTERNAL_MEMORY_HANDLE_TYPE_OPAQUE_FD_BIT) {
                var info = VkMemoryGetFdInfoKHR.calloc(stack).sType$Default()
                        .memory(image.image.dedicated).handleType(image.handleType);
                var fd = stack.mallocInt(1);
                check(KHRExternalMemoryFd.vkGetMemoryFdKHR(device, info, fd), "vkGetMemoryFdKHR");
                return fd.get(0);
            }
            var info = VkMemoryGetWin32HandleInfoKHR.calloc(stack).sType$Default()
                    .memory(image.image.dedicated).handleType(image.handleType);
            var out = stack.mallocPointer(1);
            check(KHRExternalMemoryWin32.vkGetMemoryWin32HandleKHR(device, info, out), "vkGetMemoryWin32HandleKHR");
            return out.get(0);
        }
    }

    public ImageView view(Image image) { return view(image, new ViewDesc(0, image.desc.levels)); }

    public ImageView view(Image image, ViewDesc desc) {
        if (image.retired || desc.firstLevel < 0 || desc.levels < 1 || desc.firstLevel + desc.levels > image.desc.levels) {
            throw new IllegalArgumentException("图像已退役或 mip 范围越界");
        }
        var cached = image.views.get(desc);
        if (cached != null) return cached;
        try (var stack = MemoryStack.stackPush()) {
            var info = VkImageViewCreateInfo.calloc(stack).sType$Default().image(image.handle)
                    .viewType(image.desc.viewType).format(image.desc.format);
            info.subresourceRange().set(image.desc.aspect, desc.firstLevel, desc.levels, 0, image.desc.layers);
            var out = stack.mallocLong(1);
            check(vkCreateImageView(device, info, null, out), "vkCreateImageView");
            var view = new ImageView(image, out.get(0), desc.firstLevel, desc.levels);
            image.views.put(desc, view);
            return view;
        }
    }

    public Sampler sampler(SamplerDesc desc) {
        try (var stack = MemoryStack.stackPush()) {
            var info = VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(desc.filter).minFilter(desc.filter)
                    .mipmapMode(desc.mipmapMode).addressModeU(desc.addressMode).addressModeV(desc.addressMode)
                    .addressModeW(desc.addressMode).maxLod(VK_LOD_CLAMP_NONE);
            var out = stack.mallocLong(1);
            check(vkCreateSampler(device, info, null, out), "vkCreateSampler");
            return own(new Sampler(out.get(0)));
        }
    }

    // VMA 按底层 allocation 的 nonCoherentAtomSize 对齐，并跳过一致映射。
    void flush(BufferSlice data) { vmaFlushAllocation(allocator, data.buffer.allocation, data.offset, data.bytes); }
    void invalidate(BufferSlice data) { vmaInvalidateAllocation(allocator, data.buffer.allocation, data.offset, data.bytes); }

    public void retire(GpuResource resource) {
        if (resource.retired || !live.contains(resource)) throw new IllegalStateException("重复退役或设备不符");
        resource.retired = true;
        retiring.add(resource);
    }

    public void collect(long completed) {
        for (int i = retiring.size() - 1; i >= 0; i--) {
            var resource = retiring.get(i);
            if (resource.lastUse > completed) continue;
            retiring.remove(i);
            live.remove(resource);
            destroy(resource);
        }
    }

    private void destroy(GpuResource resource) {
        allocated -= resource.bytes;
        switch (resource) {
            case Buffer b -> {
                if (b.structure != null) b.structure.destroy(device);
                vmaDestroyBuffer(allocator, b.handle, b.allocation);
            }
            case Sampler s -> vkDestroySampler(device, s.handle, null);
            case Image i -> {
                for (var view : i.views.values()) vkDestroyImageView(device, view.handle, null);
                if (i.dedicated != 0) {
                    vkDestroyImage(device, i.handle, null);
                    vkFreeMemory(device, i.dedicated, null);
                } else vmaDestroyImage(allocator, i.handle, i.allocation);
            }
        }
    }

    @Override
    public void close() {
        live.forEach(this::destroy);
        live.clear();
        retiring.clear();
        vmaDestroyAllocator(allocator);
    }
}
