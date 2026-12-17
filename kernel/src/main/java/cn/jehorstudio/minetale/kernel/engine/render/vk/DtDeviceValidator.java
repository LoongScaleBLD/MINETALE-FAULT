package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.RenderOptions;
import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.DeviceQuery;
import cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance;

import java.util.List;
import java.util.Set;

import static cn.jehorstudio.minetale.kernel.engine.render.display.DisplayTarget.*;
import static cn.jehorstudio.minetale.kernel.engine.render.display.GpuCompatibilityException.CheckStage.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.DeviceQuery.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static org.lwjgl.vulkan.VK13.*;

public final class DtDeviceValidator {
    public record DtDevicePlan(DeviceCreatePlan device, DtRenderPlan render) {}
    public record DtRenderPlan(RenderOptions options, FormatPlan formats, DtLimits limits, boolean rayQuery) {}
    public record FormatPlan(List<Integer> geometry, int depthStencil, int hdr, int output) {}
    public record DtLimits(int image2D, int image3D, long storageBytes) {}
    record DtRequirements(RenderOptions options, ShareContract sharing, int colors, int storageImages,
                          int sampledImages, Set<String> extensions) {}

    private static final int SAMPLED = VK_IMAGE_USAGE_SAMPLED_BIT;
    private static final int STORAGE = VK_IMAGE_USAGE_STORAGE_BIT;
    private static final int COLOR = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    private static final int READ = VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
    private static final int UPLOAD = VK_IMAGE_USAGE_TRANSFER_DST_BIT;
    private final DeviceQuery query;

    public DtDeviceValidator(DeviceQuery query) { this.query = query; }

    public DtDevicePlan requireCompatible(VulkanInstance instance, DisplayTarget target, RenderOptions options) {
        var physical = resolveExact(instance, target.device());
        var identity = query.identity(physical);
        if (!identity.driver().equals(target.driverUuid())) {
            throw new GpuCompatibilityException(target.device(), IDENTITY, "驱动 UUID", target.driverUuid(), identity.driver());
        }
        var sharing = target.sharing();
        if (!sharing.memoryImport() || !sharing.binarySemaphoreImport() || sharing.rgba8Tilings().isEmpty()) {
            throw new GpuCompatibilityException(target.device(), HOST, "宿主导入", "RGBA8 图像和二值信号量", sharing);
        }
        return validate(physical, requirements(options, sharing));
    }

    /** 离线目标显式指定设备，不参与宿主协商 */
    public DtDevicePlan requireReplay(VulkanInstance instance, DeviceId id, RenderOptions options) {
        return validate(resolveExact(instance, id), requirements(options, null));
    }

    public PhysicalDevice resolveExact(VulkanInstance instance, DeviceId required) {
        var matches = query.enumerate(instance).stream().filter(p -> query.identity(p).device().equals(required.deviceUuid())).toList();
        if (matches.size() != 1) throw new GpuCompatibilityException(required, IDENTITY, "匹配指定 UUID 的设备数", 1, matches.size());
        return matches.getFirst();
    }

    DtRequirements requirements(RenderOptions options, ShareContract sharing) {
        Set<String> extensions = sharing == null ? Set.of() : switch (sharing.kind()) {
            case OPAQUE_WIN32 -> Set.of("VK_KHR_external_memory_win32", "VK_KHR_external_semaphore_win32");
            case OPAQUE_FD -> Set.of("VK_KHR_external_memory_fd", "VK_KHR_external_semaphore_fd");
        };
        int sampled = options.trace() ? 10 : 8;
        // DTAA 在主着色中合成雾，反射重建另读接收面和命中面
        if (options.dtaa()) sampled = options.trace() ? 12 : 9;
        return new DtRequirements(options, sharing, options.dtaa() ? 5 : 4, 2, sampled, extensions);
    }

    private static final Set<String> RAY_EXTENSIONS = Set.of("VK_KHR_acceleration_structure",
            "VK_KHR_ray_query", "VK_KHR_deferred_host_operations");

    private DtDevicePlan validate(PhysicalDevice device, DtRequirements req) {
        var caps = query.inspect(device);
        var id = new DeviceId(query.identity(device).device());
        var features = caps.features();
        require(id, "Vulkan 版本", caps.version(), VK_API_VERSION_1_3);
        if (!features.dynamicRendering() || !features.synchronization2() || !features.timelineSemaphore()
                || !features.extendedStorageFormats()) {
            throw new GpuCompatibilityException(id, DEVICE, "特性", "动态渲染、同步 2、时间线、扩展存储格式", features);
        }
        for (String extension : req.extensions) {
            if (!caps.extensions().contains(extension)) throw new GpuCompatibilityException(id, DEVICE, extension, "可用", "缺失");
        }
        boolean rt = features.accelerationStructure() && features.rayQuery() && features.bufferDeviceAddress()
                && caps.extensions().containsAll(RAY_EXTENSIONS) && caps.maxAccelerationStructures() >= 1
                && caps.maxPrimitives() >= 1 && caps.maxInstances() >= 1
                && (req.sharing != null || !Boolean.getBoolean("dt.software"));
        if (req.sharing != null) {
            int type = semaphoreType(req.sharing);
            var support = query.semaphore(device, new SemaphoreQuery(type));
            if ((support.externalFeatures() & VK_EXTERNAL_SEMAPHORE_FEATURE_EXPORTABLE_BIT) == 0 ||
                    (support.compatibleHandles() & type) == 0) {
                throw new GpuCompatibilityException(id, DEVICE, "导出二值信号量", req.sharing.kind(), support);
            }
        }
        require(id, "颜色附件", caps.maxColors(), req.colors);
        require(id, "每阶段 SSBO", caps.maxStorageBuffers(), 8);
        require(id, "每阶段存储图", caps.maxStorageImages(), req.storageImages);
        require(id, "每阶段采样图", caps.maxSampledImages(), req.sampledImages);
        require(id, "每阶段采样器", caps.maxSamplers(), req.sampledImages);
        require(id, "每阶段资源", caps.maxResources(), 9 + req.storageImages + req.sampledImages);
        require(id, "工作组线程", caps.maxInvocations(), 512);
        require(id, "工作组 X", caps.maxGroupX(), 128);
        require(id, "工作组 Y", caps.maxGroupY(), 16);
        require(id, "工作组 Z", caps.maxGroupZ(), 8);
        require(id, "工作组共享字节", caps.sharedBytes(), 8196);
        require(id, "阴影 SSBO", caps.maxStorageRange(), TraceLayout.of(TraceLayout.SHADOW_LIGHTS, 0).requiredBytes());
        // 仅间接光使用三维图像，体积雾只需要二维 HDR 采样和存储。
        int maxVolume = req.options.radiosity() ? 6 * DtResources.RADIOSITY_SIZE : 1;
        require(id, "体纹理", caps.maxImage3D(), maxVolume);
        var volume = checkImage(device, VK_FORMAT_R16G16B16A16_SFLOAT, VK_IMAGE_TYPE_3D, STORAGE | SAMPLED | READ, 0);
        int volumeSize = Math.min(Math.min(volume.maxWidth(), volume.maxHeight()), volume.maxDepth());
        require(id, "体纹理可用边长", volumeSize, maxVolume);
        var limits = new DtLimits(caps.maxImage2D(), volumeSize, caps.maxStorageRange());
        var formats = chooseFormats(device, req);
        return new DtDevicePlan(planDevice(device, req, caps, rt), new DtRenderPlan(req.options, formats, limits, rt));
    }

    private static void require(DeviceId id, String what, long actual, long required) {
        if (actual < required) throw new GpuCompatibilityException(id, DEVICE, what, required, actual);
    }

    private DeviceCreatePlan planDevice(PhysicalDevice physical, DtRequirements req, DeviceCaps caps, boolean rt) {
        int flags = VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT;
        var family = caps.families().stream().filter(q -> q.count() > 0 && (q.flags() & flags) == flags).findFirst()
                .orElseThrow(() -> new GpuCompatibilityException(new DeviceId(query.identity(physical).device()), DEVICE,
                        "队列族", "同时支持图形与计算", caps.families()));
        var extensions = new java.util.HashSet<>(req.extensions);
        if (rt) extensions.addAll(RAY_EXTENSIONS);
        return new DeviceCreatePlan(physical, new FeatureSet(true, true, true, false, true, rt, rt, rt),
                Set.copyOf(extensions), List.of(new QueueRequest(family.index(), 1)));
    }

    FormatPlan chooseFormats(PhysicalDevice device, DtRequirements req) {
        int rgba = VK_FORMAT_R8G8B8A8_UNORM, hdr = VK_FORMAT_R16G16B16A16_SFLOAT;
        int depth = VK_FORMAT_R32_SFLOAT;
        checkFormat(device, VK_FORMAT_R8G8B8A8_SRGB, SAMPLED | UPLOAD, true);
        checkFormat(device, rgba, SAMPLED | UPLOAD, true);
        checkFormat(device, rgba, COLOR | READ, false);
        checkFormat(device, hdr, SAMPLED | UPLOAD, true);
        checkFormat(device, hdr, COLOR | SAMPLED | READ, false);
        checkFormat(device, hdr, STORAGE | SAMPLED | READ, true);
        checkFormat(device, depth, COLOR | SAMPLED | READ, false);
        if (req.options.dtaa()) {
            checkFormat(device, VK_FORMAT_R32G32_UINT, COLOR | SAMPLED | READ, false);
            if (req.options.trace()) {
                int hits = req.options.reflectionScale() == 1f ? VK_FORMAT_R32_UINT : VK_FORMAT_R32G32_UINT;
                checkFormat(device, hits, STORAGE | SAMPLED | READ, false);
            }
        }
        if (req.options.smaa()) {
            checkFormat(device, rgba, COLOR | SAMPLED | READ, false);
            checkFormat(device, VK_FORMAT_R8G8_UNORM, STORAGE | SAMPLED | READ, true);
            checkFormat(device, VK_FORMAT_R8G8_UNORM, SAMPLED | UPLOAD, true);
            checkFormat(device, VK_FORMAT_R8_UNORM, SAMPLED | UPLOAD, true);
        }
        int usage = VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;
        int tests = supported(device, VK_FORMAT_D32_SFLOAT_S8_UINT, usage) ? VK_FORMAT_D32_SFLOAT_S8_UINT : VK_FORMAT_D24_UNORM_S8_UINT;
        checkFormat(device, tests, usage, false);
        var geometry = req.options.dtaa() ? List.of(hdr, hdr, depth, hdr, VK_FORMAT_R32G32_UINT)
                : List.of(hdr, hdr, depth, hdr);
        return new FormatPlan(geometry, tests, hdr, rgba);
    }

    private ImageSupport checkImage(PhysicalDevice device, int format, int type, int usage, int flags) {
        var request = new ImageQuery(format, type, VK_IMAGE_TILING_OPTIMAL, usage, flags, 0);
        var result = query.image(device, request);
        if (!result.supported()) throw new GpuCompatibilityException(new DeviceId(query.identity(device).device()),
                FORMAT, "图像用途", request, result);
        return result;
    }

    private boolean supported(PhysicalDevice device, int format, int usage) {
        return query.image(device, new ImageQuery(format, VK_IMAGE_TYPE_2D, VK_IMAGE_TILING_OPTIMAL, usage, 0, 0)).supported();
    }

    private void checkFormat(PhysicalDevice device, int format, int usage, boolean linear) {
        var caps = query.format(device, format);
        if (!supported(device, format, usage) || (linear && (caps.optimal() & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) == 0)) {
            throw new GpuCompatibilityException(new DeviceId(query.identity(device).device()), FORMAT, "VkFormat " + format,
                    "用途 " + usage + "，线性过滤 " + linear, caps);
        }
    }

    static int semaphoreType(ShareContract sharing) {
        return sharing.kind() == HandleKind.OPAQUE_FD ? VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_OPAQUE_FD_BIT :
                VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_OPAQUE_WIN32_BIT;
    }

    public SharedImageDesc requireSharedImage(PhysicalDevice device, DisplayTarget target, Extent extent, FormatPlan formats) {
        var contract = target.sharing();
        int type = contract.kind() == HandleKind.OPAQUE_FD ? VK_EXTERNAL_MEMORY_HANDLE_TYPE_OPAQUE_FD_BIT :
                VK_EXTERNAL_MEMORY_HANDLE_TYPE_OPAQUE_WIN32_BIT;
        for (var tiling : Tiling.values()) {
            if (!contract.rgba8Tilings().contains(tiling)) continue;
            int vkTiling = tiling == Tiling.OPTIMAL ? VK_IMAGE_TILING_OPTIMAL : VK_IMAGE_TILING_LINEAR;
            var result = query.image(device, new ImageQuery(formats.output, VK_IMAGE_TYPE_2D, vkTiling, COLOR, 0, type));
            if (result.supported() && (result.externalFeatures() & VK_EXTERNAL_MEMORY_FEATURE_EXPORTABLE_BIT) != 0 &&
                    (result.compatibleHandles() & type) != 0 && extent.width() <= result.maxWidth() && extent.height() <= result.maxHeight()) {
                return new SharedImageDesc(ImageDesc.color(formats.output, extent.width(), extent.height(), COLOR), type, vkTiling);
            }
        }
        throw new GpuCompatibilityException(target.device(), FORMAT, "共享 RGBA8 颜色附件", extent, contract);
    }
}
