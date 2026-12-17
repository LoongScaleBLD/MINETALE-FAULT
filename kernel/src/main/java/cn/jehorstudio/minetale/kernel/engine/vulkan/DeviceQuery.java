package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

import static org.lwjgl.vulkan.VK13.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;

/** 物理设备的原始能力
 * <p>每次查询完成后保留 Java 值和实例借出的物理设备句柄 */
public final class DeviceQuery {
    public record PhysicalDevice(VulkanInstance instance, VkPhysicalDevice handle) {}
    public record DeviceIdentity(UUID device, UUID driver) {}
    public record FeatureSet(boolean dynamicRendering, boolean synchronization2, boolean timelineSemaphore,
                             boolean imageCubeArray, boolean extendedStorageFormats, boolean bufferDeviceAddress,
                             boolean accelerationStructure, boolean rayQuery) {}
    public record QueueFamily(int index, int flags, int count, int timestampBits) {}
    public record DeviceCaps(String name, int version, FeatureSet features, Set<String> extensions,
                             List<QueueFamily> families, int maxColors, int maxImage2D, int maxImage3D,
                             int maxCube, int maxLayers, long maxStorageRange, int maxStorageBuffers,
                             int maxStorageImages, int maxSampledImages, int maxSamplers, long maxResources,
                             int maxInvocations, int maxGroupX, int maxGroupY, int maxGroupZ,
                             int sharedBytes, float timestampPeriod, long atomSize, long maxInstances,
                             long maxPrimitives, int scratchAlignment, int maxAccelerationStructures) {}
    public record FormatCaps(int optimal, int linear) {}
    public record ImageQuery(int format, int type, int tiling, int usage, int flags, int handleType) {}
    public record ImageSupport(boolean supported, int maxWidth, int maxHeight, int maxDepth, int maxLayers,
                               int maxLevels, int externalFeatures, int compatibleHandles) {}
    public record SemaphoreQuery(int handleType) {}
    public record SemaphoreSupport(int externalFeatures, int compatibleHandles) {}
    public record QueueRequest(int family, float priority) {}
    public record DeviceCreatePlan(PhysicalDevice physical, FeatureSet features,
                                   Set<String> extensions, List<QueueRequest> queues) {}

    public List<PhysicalDevice> enumerate(VulkanInstance instance) {
        try (var stack = MemoryStack.stackPush()) {
            var count = stack.mallocInt(1);
            check(vkEnumeratePhysicalDevices(instance.handle(), count, null), "vkEnumeratePhysicalDevices");
            var devices = stack.mallocPointer(count.get(0));
            check(vkEnumeratePhysicalDevices(instance.handle(), count, devices), "vkEnumeratePhysicalDevices");
            var result = new ArrayList<PhysicalDevice>();
            for (int i = 0; i < count.get(0); ++i) {
                result.add(new PhysicalDevice(instance, new VkPhysicalDevice(devices.get(i), instance.handle())));
            }
            return List.copyOf(result);
        }
    }

    public DeviceIdentity identity(PhysicalDevice device) {
        try (var stack = MemoryStack.stackPush()) {
            var ids = VkPhysicalDeviceIDProperties.calloc(stack).sType$Default();
            var props = VkPhysicalDeviceProperties2.calloc(stack).sType$Default().pNext(ids);
            vkGetPhysicalDeviceProperties2(device.handle, props);
            return new DeviceIdentity(uuid(ids.deviceUUID()), uuid(ids.driverUUID()));
        }
    }

    private static UUID uuid(ByteBuffer bytes) {
        bytes.order(ByteOrder.BIG_ENDIAN);
        return new UUID(bytes.getLong(0), bytes.getLong(8));
    }

    public DeviceCaps inspect(PhysicalDevice device) {
        try (var stack = MemoryStack.stackPush()) {
            var asProps = VkPhysicalDeviceAccelerationStructurePropertiesKHR.calloc(stack).sType$Default();
            var props = VkPhysicalDeviceProperties2.calloc(stack).sType$Default().pNext(asProps);
            vkGetPhysicalDeviceProperties2(device.handle, props);
            var properties = props.properties();
            var limits = properties.limits();
            var ray = VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack).sType$Default();
            var accel = VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).sType$Default().pNext(ray.address());
            var f13 = VkPhysicalDeviceVulkan13Features.calloc(stack).sType$Default().pNext(accel.address());
            var f12 = VkPhysicalDeviceVulkan12Features.calloc(stack).sType$Default().pNext(f13.address());
            var features = VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(f12.address());
            vkGetPhysicalDeviceFeatures2(device.handle, features);
            var supported = new FeatureSet(f13.dynamicRendering(), f13.synchronization2(), f12.timelineSemaphore(),
                    features.features().imageCubeArray(), features.features().shaderStorageImageExtendedFormats(),
                    f12.bufferDeviceAddress(), accel.accelerationStructure(), ray.rayQuery());
            var count = stack.mallocInt(1);
            check(vkEnumerateDeviceExtensionProperties(device.handle, (String) null, count, null), "vkEnumerateDeviceExtensionProperties");
            Set<String> names = new HashSet<>();
            try (var extensions = VkExtensionProperties.malloc(count.get(0))) {
                check(vkEnumerateDeviceExtensionProperties(device.handle, (String) null, count, extensions), "vkEnumerateDeviceExtensionProperties");
                for (var ext : extensions) names.add(ext.extensionNameString());
            }
            vkGetPhysicalDeviceQueueFamilyProperties(device.handle, count, null);
            var queues = VkQueueFamilyProperties.calloc(count.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(device.handle, count, queues);
            List<QueueFamily> families = new ArrayList<>();
            for (var q : queues) {
                families.add(new QueueFamily(families.size(), q.queueFlags(), q.queueCount(), q.timestampValidBits()));
            }
            return new DeviceCaps(properties.deviceNameString(), properties.apiVersion(), supported,
                    Set.copyOf(names), List.copyOf(families), limits.maxColorAttachments(), limits.maxImageDimension2D(),
                    limits.maxImageDimension3D(), limits.maxImageDimensionCube(), limits.maxImageArrayLayers(),
                    Integer.toUnsignedLong(limits.maxStorageBufferRange()), limits.maxPerStageDescriptorStorageBuffers(),
                    limits.maxPerStageDescriptorStorageImages(), limits.maxPerStageDescriptorSampledImages(),
                    limits.maxPerStageDescriptorSamplers(), Integer.toUnsignedLong(limits.maxPerStageResources()), limits.maxComputeWorkGroupInvocations(),
                    limits.maxComputeWorkGroupSize(0), limits.maxComputeWorkGroupSize(1), limits.maxComputeWorkGroupSize(2),
                    limits.maxComputeSharedMemorySize(), limits.timestampPeriod(), limits.nonCoherentAtomSize(), asProps.maxInstanceCount(),
                    asProps.maxPrimitiveCount(), asProps.minAccelerationStructureScratchOffsetAlignment(),
                    Math.min(asProps.maxPerStageDescriptorAccelerationStructures(), asProps.maxDescriptorSetAccelerationStructures()));
        }
    }

    public FormatCaps format(PhysicalDevice device, int format) {
        try (var stack = MemoryStack.stackPush()) {
            var props = VkFormatProperties.calloc(stack);
            vkGetPhysicalDeviceFormatProperties(device.handle, format, props);
            return new FormatCaps(props.optimalTilingFeatures(), props.linearTilingFeatures());
        }
    }

    public ImageSupport image(PhysicalDevice device, ImageQuery query) {
        try (var stack = MemoryStack.stackPush()) {
            var input = VkPhysicalDeviceImageFormatInfo2.calloc(stack).sType$Default().format(query.format)
                    .type(query.type).tiling(query.tiling).usage(query.usage).flags(query.flags);
            var props = VkImageFormatProperties2.calloc(stack).sType$Default();
            var ext = VkExternalImageFormatProperties.calloc(stack).sType$Default();
            if (query.handleType != 0) {
                input.pNext(VkPhysicalDeviceExternalImageFormatInfo.calloc(stack).sType$Default().handleType(query.handleType));
                props.pNext(ext);
            }
            int result = vkGetPhysicalDeviceImageFormatProperties2(device.handle, input, props);
            if (result == VK_ERROR_FORMAT_NOT_SUPPORTED) return new ImageSupport(false, 0, 0, 0, 0, 0, 0, 0);
            check(result, "vkGetPhysicalDeviceImageFormatProperties2");
            var image = props.imageFormatProperties();
            var memory = ext.externalMemoryProperties();
            return new ImageSupport(true, image.maxExtent().width(), image.maxExtent().height(), image.maxExtent().depth(),
                    image.maxArrayLayers(), image.maxMipLevels(), memory.externalMemoryFeatures(), memory.compatibleHandleTypes());
        }
    }

    public SemaphoreSupport semaphore(PhysicalDevice device, SemaphoreQuery query) {
        try (var stack = MemoryStack.stackPush()) {
            var input = VkPhysicalDeviceExternalSemaphoreInfo.calloc(stack).sType$Default().handleType(query.handleType);
            var props = VkExternalSemaphoreProperties.calloc(stack).sType$Default();
            vkGetPhysicalDeviceExternalSemaphoreProperties(device.handle, input, props);
            return new SemaphoreSupport(props.externalSemaphoreFeatures(), props.compatibleHandleTypes());
        }
    }
}
