package cn.jehorstudio.minetale.kernel.engine.vulkan;

import java.util.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static org.lwjgl.vulkan.VK13.*;
import static org.lwjgl.vulkan.KHRSynchronization2.VK_ACCESS_2_ACCELERATION_STRUCTURE_READ_BIT_KHR;
import static org.lwjgl.vulkan.KHRSynchronization2.VK_ACCESS_2_ACCELERATION_STRUCTURE_WRITE_BIT_KHR;
import static org.lwjgl.vulkan.KHRSynchronization2.VK_PIPELINE_STAGE_2_ACCELERATION_STRUCTURE_BUILD_BIT_KHR;

/** 保持步骤次序，按缓冲区字节范围或图像 mip 范围生成 Synchronization2 依赖 */
public final class PlanCompiler {
    private static final long TRANSFER = VK_PIPELINE_STAGE_2_ALL_TRANSFER_BIT;
    private static final long COLOR = VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT;
    private static final long DEPTH = VK_PIPELINE_STAGE_2_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_2_LATE_FRAGMENT_TESTS_BIT;
    private static final int LOCAL = VK_QUEUE_FAMILY_IGNORED;
    private static final int EXTERNAL = VK_QUEUE_FAMILY_EXTERNAL;

    record Use(GpuResource resource, long start, long end, long stages, long access, boolean write,
               int layout, int family) {
        Use merge(Use other) {
            if (layout != other.layout || family != other.family) throw new IllegalStateException("同一步骤的图像布局冲突");
            return new Use(resource, Math.min(start, other.start), Math.max(end, other.end),
                    stages | other.stages, access | other.access, write || other.write, layout, family);
        }
    }

    static final class AccessList {
        final List<Use> ranges = new ArrayList<>();
        final Set<GpuResource> resources = new HashSet<>();

        void add(Use next) {
            if (next.resource.retired) throw new IllegalStateException("命令引用了已退役资源");
            if (!resources.add(next.resource)) {
                for (int i = 0; i < ranges.size(); ++i) {
                    var prior = ranges.get(i);
                    if (prior.resource == next.resource && prior.end > next.start && next.end > prior.start) {
                        ranges.set(i, prior.merge(next));
                        return;
                    }
                }
            }
            ranges.add(next);
        }

        void buffer(BufferSlice data, long stages, long access, boolean write) {
            add(new Use(data.buffer(), data.offset(), data.offset() + data.bytes(), stages, access, write, 0, LOCAL));
        }

        void image(ImageView view, long stages, long access, boolean write, int layout) {
            add(new Use(view.image(), view.firstLevel(), view.firstLevel() + view.levels(), stages, access, write, layout, LOCAL));
        }

        void shader(Bindings bindings) {
            for (var entry : bindings.entries()) {
                int flags = entry.binding().stages();
                long stages = 0;
                if ((flags & VK_SHADER_STAGE_VERTEX_BIT) != 0) stages |= VK_PIPELINE_STAGE_2_VERTEX_SHADER_BIT;
                if ((flags & VK_SHADER_STAGE_FRAGMENT_BIT) != 0) stages |= VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT;
                if ((flags & VK_SHADER_STAGE_COMPUTE_BIT) != 0) stages |= VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT;
                if (entry.buffer() != null && entry.buffer().buffer().structure != null) {
                    var structure = entry.buffer().buffer().structure;
                    buffer(entry.buffer(), stages, VK_ACCESS_2_ACCELERATION_STRUCTURE_READ_BIT_KHR, false);
                    for (var bottom : structure.bottoms) buffer(bottom.storage.slice(), stages,
                            VK_ACCESS_2_ACCELERATION_STRUCTURE_READ_BIT_KHR, false);
                    continue;
                }
                boolean write = entry.access() != Bindings.Access.READ;
                long mask = switch (entry.binding().type()) {
                    case VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER -> VK_ACCESS_2_UNIFORM_READ_BIT;
                    case VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER -> VK_ACCESS_2_SHADER_SAMPLED_READ_BIT;
                    default -> switch (entry.access()) {
                        case READ -> VK_ACCESS_2_SHADER_STORAGE_READ_BIT;
                        case WRITE -> VK_ACCESS_2_SHADER_STORAGE_WRITE_BIT;
                        case READ_WRITE -> VK_ACCESS_2_SHADER_STORAGE_WRITE_BIT | VK_ACCESS_2_SHADER_STORAGE_READ_BIT;
                    };
                };
                if (entry.sampler() != null) {
                    if (entry.sampler().retired) throw new IllegalStateException("已退役的采样器");
                    resources.add(entry.sampler());
                }
                if (entry.buffer() != null) buffer(entry.buffer(), stages, mask, write);
                else image(entry.image(), stages, mask, write, entry.layout());
            }
        }
    }

    private record History(long writes, long writeMask, long reads, long readMask, int layout, int family) {
        static final History EMPTY = new History(0, 0, 0, 0, VK_IMAGE_LAYOUT_UNDEFINED, LOCAL);
    }
    private record Range(long start, long end, History history) {}
    public record Barrier(GpuResource resource, long start, long end, long srcStage, long srcAccess,
                          long dstStage, long dstAccess, int oldLayout, int newLayout, int srcFamily, int dstFamily) {}
    public record DependencyBatch(List<Barrier> barriers) {}
    public record CompiledStep(Step step, DependencyBatch before, DependencyBatch after, List<Use> accesses) {}
    public record CompiledPlan(List<CompiledStep> steps, Set<GpuResource> resources, SubmittedState next) {}
    public static final class SubmittedState {
        private final Map<GpuResource, List<Range>> ranges = new HashMap<>();
        private long serial;
    }
    private static final DependencyBatch EMPTY = new DependencyBatch(List.of());
    private SubmittedState submitted = new SubmittedState();

    public SubmittedState lastSubmitted() { return submitted; }

    public CompiledPlan compile(FramePlan plan, SubmittedState lastSubmitted) {
        var state = new SubmittedState();
        lastSubmitted.ranges.forEach((k, v) -> {
            if (!k.retired) state.ranges.put(k, v);
        });
        var steps = new ArrayList<CompiledStep>(plan.steps.size());
        boolean dump = Boolean.getBoolean("dt.dumpPlan");
        var used = new HashSet<GpuResource>();
        for (var step : plan.steps) {
            var access = accesses(step);
            used.addAll(access.resources);
            var barriers = before(access, state);
            var after = EMPTY;
            if (step instanceof TransferOp op && op.readback()) {
                var host = new AccessList();
                host.buffer(op.dest(), VK_PIPELINE_STAGE_2_HOST_BIT, VK_ACCESS_2_HOST_READ_BIT, false);
                after = before(host, state);
            }
            steps.add(new CompiledStep(step, barriers, after, dump ? access.ranges : List.of()));
        }
        return new CompiledPlan(steps, used, state);
    }

    public void commit(CompiledPlan plan, long serial) {
        if (serial <= submitted.serial) throw new IllegalStateException("时间线未递增");
        submitted = plan.next;
        submitted.serial = serial;
    }

    AccessList accesses(Step step) {
        var list = new AccessList();
        switch (step) {
            case Build build -> {
                long stage = VK_PIPELINE_STAGE_2_ACCELERATION_STRUCTURE_BUILD_BIT_KHR;
                long read = VK_ACCESS_2_ACCELERATION_STRUCTURE_READ_BIT_KHR;
                long write = VK_ACCESS_2_ACCELERATION_STRUCTURE_WRITE_BIT_KHR;
                list.buffer(build.input().slice(), stage, VK_ACCESS_2_SHADER_READ_BIT, false);
                list.buffer(build.scratch().slice(), stage, read | write, true);
                var target = build.target();
                for (var bottom : target.bottoms) list.buffer(bottom.storage.slice(), stage, read, false);
                list.buffer(target.storage.slice(), stage, build.update() ? read | write : write, true);
            }
            case Dispatch dispatch -> {
                list.shader(dispatch.call().bindings());
                if (dispatch.indirect() != null) list.buffer(dispatch.indirect(), VK_PIPELINE_STAGE_2_DRAW_INDIRECT_BIT,
                        VK_ACCESS_2_INDIRECT_COMMAND_READ_BIT, false);
            }
            case Graphics graphics -> {
                for (var color : graphics.target().colors()) {
                    long read = color.load() == VK_ATTACHMENT_LOAD_OP_LOAD ? VK_ACCESS_2_COLOR_ATTACHMENT_READ_BIT : 0;
                    list.image(color.view(), COLOR, VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT | read,
                            true, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
                }
                var depth = graphics.target().tests();
                if (depth != null) list.image(depth.view(), DEPTH, VK_ACCESS_2_DEPTH_STENCIL_ATTACHMENT_READ_BIT |
                        VK_ACCESS_2_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT, true, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
                var seen = new HashSet<Bindings>();
                for (var draw : graphics.draws()) if (seen.add(draw.bindings())) list.shader(draw.bindings());
            }
            case TransferOp op -> {
                if (op.source() != null) list.buffer(op.source(), TRANSFER, VK_ACCESS_2_TRANSFER_READ_BIT, false);
                if (op.dest() != null) list.buffer(op.dest(), TRANSFER, VK_ACCESS_2_TRANSFER_WRITE_BIT, true);
                if (op.image() != null) {
                    var image = op.image();
                    list.add(new Use(image.view().image(), image.mip(), image.mip() + 1, TRANSFER,
                            op.readback() ? VK_ACCESS_2_TRANSFER_READ_BIT : VK_ACCESS_2_TRANSFER_WRITE_BIT,
                            !op.readback(), op.readback() ? VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL :
                            VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, LOCAL));
                }
            }
            case External ext -> {
                var view = ext.view();
                if (ext.acquire()) list.image(view, COLOR, VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                        false, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
                else list.add(new Use(view.image(), view.firstLevel(), view.firstLevel() + view.levels(),
                        0, 0, true, VK_IMAGE_LAYOUT_GENERAL, EXTERNAL));
            }
        }
        return list;
    }

    DependencyBatch before(AccessList next, SubmittedState state) {
        var barriers = new ArrayList<Barrier>();
        for (Use use : next.ranges) {
            var prior = state.ranges.get(use.resource);
            if (prior == null) {
                var history = transition(use, use.start, use.end, History.EMPTY, barriers);
                state.ranges.put(use.resource, List.of(new Range(use.start, use.end, history)));
            } else if (prior.size() == 1 && prior.getFirst().start == use.start && prior.getFirst().end == use.end) {
                var history = transition(use, use.start, use.end, prior.getFirst().history, barriers);
                if (history != prior.getFirst().history) state.ranges.put(use.resource, List.of(new Range(use.start, use.end, history)));
            } else {
                // 分裂覆盖部分，保留未访问的相邻区间。相同状态的连续区间再次合并。
                var result = new ArrayList<Range>(prior.size() + 2);
                long cursor = use.start;
                for (var old : prior) {
                    if (old.end <= use.start) {
                        append(result, old.start, old.end, old.history);
                        continue;
                    }
                    if (old.start >= use.end) {
                        if (cursor < use.end) append(result, cursor, use.end, transition(use, cursor, use.end, History.EMPTY, barriers));
                        cursor = use.end;
                        append(result, old.start, old.end, old.history);
                        continue;
                    }
                    if (old.start < use.start) append(result, old.start, use.start, old.history);
                    if (cursor < old.start) append(result, cursor, old.start, transition(use, cursor, old.start, History.EMPTY, barriers));
                    long start = Math.max(old.start, use.start);
                    cursor = Math.min(old.end, use.end);
                    append(result, start, cursor, transition(use, start, cursor, old.history, barriers));
                    if (old.end > use.end) append(result, use.end, old.end, old.history);
                }
                if (cursor < use.end) append(result, cursor, use.end, transition(use, cursor, use.end, History.EMPTY, barriers));
                state.ranges.put(use.resource, result);
            }
        }
        return barriers.isEmpty() ? EMPTY : new DependencyBatch(barriers);
    }

    private static void append(List<Range> result, long start, long end, History history) {
        if (!result.isEmpty() && result.getLast().end == start && result.getLast().history.equals(history)) {
            start = result.removeLast().start;
        }
        result.add(new Range(start, end, history));
    }

    private static History transition(Use use, long start, long end, History old, List<Barrier> barriers) {
        boolean owner = old.family != use.family;
        boolean change = old.layout != use.layout || owner;
        boolean replace = change || use.write;
        boolean visible = (old.reads & use.stages) == use.stages && (old.readMask & use.access) == use.access;
        if (!replace && visible) return old;
        if (change || old.writes != 0 || (use.write && old.reads != 0)) {
            barriers.add(new Barrier(use.resource, start, end, old.writes | (replace ? old.reads : 0), old.writeMask,
                    use.stages, use.access, old.layout, use.layout, old.family, use.family));
        }
        if (use.write) return new History(use.stages, use.access, 0, 0, use.layout, use.family);
        if (change) {
            // 布局变化本身也写内存。新布局下的首读已可见，新阶段读需接续这次转换。
            return new History(use.stages, 0, use.stages, use.access, use.layout, use.family);
        }
        return new History(old.writes, old.writeMask, old.reads | use.stages, old.readMask | use.access, use.layout, use.family);
    }
}
