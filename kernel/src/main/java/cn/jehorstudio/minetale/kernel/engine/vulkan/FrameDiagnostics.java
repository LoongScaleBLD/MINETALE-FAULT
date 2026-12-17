package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.Consumer;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.PlanCompiler.CompiledPlan;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.EXTDebugUtils.*;
import static org.lwjgl.vulkan.VK13.*;

/** 查询和回读在对应的时间线完成后交付 */
public final class FrameDiagnostics implements AutoCloseable {
    public record FrameReport(long serial, double gpuNs, long prepareNs, long recordNs, Map<String, Double> steps) {}
    public record CapturePoint(String name, long bytes, Consumer<ByteBuffer> accept) {}
    private record Pending(CapturePoint point, TransferArena.ReadbackSlice slice) {}
    private final VulkanDevice device;
    private final TransferArena arena;
    private final boolean profile, timings, labels;
    private final List<Pending> captures = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final long tickMask;
    private long pool, serial, preparation, recording;
    private int capacity, count;

    FrameDiagnostics(VulkanDevice device, TransferArena arena) {
        this.device = device;
        this.arena = arena;
        int bits = device.caps().families().get(device.queue().family()).timestampBits();
        tickMask = bits == 64 ? -1L : (1L << bits) - 1;
        profile = Boolean.getBoolean("dt.profile");
        timings = profile || Boolean.getBoolean("dt.timings");
        if (timings && bits == 0) throw new IllegalStateException("该队列不支持时间戳");
        labels = device.debug() && (profile || Boolean.getBoolean("dt.labels") || Boolean.getBoolean("dt.validation"));
    }

    public void name(GpuResource resource, String name) {
        if (!labels) return;
        int type = switch (resource) {
            case Image ignored -> VK_OBJECT_TYPE_IMAGE;
            case Buffer ignored -> VK_OBJECT_TYPE_BUFFER;
            case Sampler ignored -> VK_OBJECT_TYPE_SAMPLER;
        };
        try (var stack = MemoryStack.stackPush()) {
            var info = VkDebugUtilsObjectNameInfoEXT.calloc(stack).sType$Default()
                    .objectType(type).objectHandle(resource.handle).pObjectName(stack.UTF8(name));
            check(vkSetDebugUtilsObjectNameEXT(device.handle(), info), "vkSetDebugUtilsObjectNameEXT");
        }
    }

    void begin(VkCommandBuffer cmd, int steps) {
        if (!timings) return;
        int needed = profile ? 2 * steps + 2 : 2;
        if (needed > capacity) {
            try (var stack = MemoryStack.stackPush()) {
                var info = VkQueryPoolCreateInfo.calloc(stack).sType$Default().queryType(VK_QUERY_TYPE_TIMESTAMP).queryCount(needed);
                var out = stack.mallocLong(1);
                check(vkCreateQueryPool(device.handle(), info, null, out), "vkCreateQueryPool");
                if (pool != 0) vkDestroyQueryPool(device.handle(), pool, null);
                capacity = needed;
                pool = out.get(0);
            }
        }
        vkCmdResetQueryPool(cmd, pool, 0, needed);
        count = 0;
        timestamp(cmd);
    }

    private void timestamp(VkCommandBuffer cmd) {
        vkCmdWriteTimestamp2(cmd, VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT, pool, count++);
    }

    void beginStep(VkCommandBuffer cmd, String label) {
        if (labels) {
            try (var stack = MemoryStack.stackPush()) {
                var info = VkDebugUtilsLabelEXT.calloc(stack).sType$Default().pLabelName(stack.UTF8(label));
                vkCmdBeginDebugUtilsLabelEXT(cmd, info);
            }
        }
        if (profile) {
            names.add(label);
            timestamp(cmd);
        }
    }

    void endStep(VkCommandBuffer cmd) {
        if (profile) timestamp(cmd);
        if (labels) vkCmdEndDebugUtilsLabelEXT(cmd);
    }

    void end(VkCommandBuffer cmd) { if (timings) timestamp(cmd); }

    public void capture(FramePlan plan, CapturePoint point, CopySource src) {
        var slice = arena.reserve(point.bytes, 16);
        plan.readback("Capture." + point.name, src, slice);
        captures.add(new Pending(point, slice));
    }

    public void cpu(long prepareNs, long recordNs) {
        preparation = prepareNs;
        recording = recordNs;
    }

    void submitted(long value) {
        if (timings || !captures.isEmpty()) serial = value;
    }

    void cancel() {
        names.clear();
        captures.clear();
        serial = 0;
    }

    public Optional<FrameReport> poll(long completed) {
        if (serial == 0 || serial > completed) return Optional.empty();
        try {
            for (var pending : captures) pending.point.accept.accept(arena.readCompleted(pending.slice, completed));
            if (!timings) return Optional.empty();
            try (var stack = MemoryStack.stackPush()) {
                var values = stack.mallocLong(count);
                check(vkGetQueryPoolResults(device.handle(), pool, 0, count, values, 8, VK_QUERY_RESULT_64_BIT), "vkGetQueryPoolResults");
                double scale = device.caps().timestampPeriod();
                var steps = new LinkedHashMap<String, Double>();
                for (int i = 0; i < names.size(); ++i) {
                    double ns = ((values.get(i * 2 + 2) - values.get(i * 2 + 1)) & tickMask) * scale;
                    steps.merge(names.get(i), ns, Double::sum);
                }
                double ns = ((values.get(count - 1) - values.get(0)) & tickMask) * scale;
                return Optional.of(new FrameReport(serial, ns, preparation, recording, steps));
            }
        } finally {
            cancel();
        }
    }

    public String describe(CompiledPlan plan) {
        var text = new StringBuilder();
        for (var step : plan.steps()) {
            text.append(step.step().label()).append('\n');
            for (var access : step.accesses()) text.append("  ").append(access).append('\n');
            for (var barrier : step.before().barriers()) text.append("  ").append(barrier).append('\n');
            for (var barrier : step.after().barriers()) text.append("  ").append(barrier).append('\n');
        }
        return text.toString();
    }

    @Override
    public void close() {
        if (pool != 0) vkDestroyQueryPool(device.handle(), pool, null);
    }
}
