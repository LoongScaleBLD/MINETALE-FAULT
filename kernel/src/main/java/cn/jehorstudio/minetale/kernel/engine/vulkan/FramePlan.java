package cn.jehorstudio.minetale.kernel.engine.vulkan;

import java.util.ArrayList;
import java.util.List;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.SubmissionQueue.ExternalSync;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.TransferArena.*;

public final class FramePlan {
    public record Extent2D(int width, int height) {}
    public record Groups(int x, int y, int z) {
        public Groups {
            if (x < 1 || y < 1 || z < 1) throw new IllegalArgumentException("无效的工作组数");
        }
    }
    public record PushData(int... words) {
        public static final PushData NONE = new PushData();
        public static int bits(float value) { return Float.floatToRawIntBits(value); }
    }
    public record KernelCall(ComputePipeline pipeline, Bindings bindings, PushData constants) {}
    public record Draw(GraphicsPipeline pipeline, Bindings bindings, PushData constants,
                       int vertices, int instances, int firstVertex, int firstInstance) {}
    public static final class DrawList extends ArrayList<Draw> {}
    public record ColorAttachment(ImageView view, int load, int store, int clearR, int clearG, int clearB, int clearA) {}
    public record DepthStencilAttachment(ImageView view, int load, int store, float depth, int stencil) {}
    public record RenderingInfo(Extent2D extent, List<ColorAttachment> colors, DepthStencilAttachment tests) {}
    public record ImageRegion(ImageView view, int level) {
        public ImageRegion {
            if (level < 0 || level >= view.levels()) throw new IllegalArgumentException("图像 mip 越界");
        }
        public int mip() { return view.firstLevel() + level; }
    }
    public record CopySource(BufferSlice buffer, ImageRegion image) {
        public CopySource(BufferSlice slice) { this(slice, null); }
        public CopySource(ImageRegion region) { this(null, region); }
        public CopySource {
            if ((buffer == null) == (image == null)) throw new IllegalArgumentException("复制要求唯一来源");
        }
    }

    public sealed interface Step permits TransferOp, Dispatch, Graphics, External, Build {
        String label();
    }
    record TransferOp(String label, BufferSlice source, BufferSlice dest, ImageRegion image,
                      int value, boolean readback) implements Step {}
    record Build(String label, AccelerationStructure target, Buffer input, Buffer scratch, int count, boolean update) implements Step {}
    record Dispatch(String label, KernelCall call, Groups groups, BufferSlice indirect) implements Step {}
    record Graphics(String label, RenderingInfo target, DrawList draws) implements Step {}
    record External(String label, ImageView view, boolean acquire) implements Step {}

    final List<Step> steps = new ArrayList<>();

    public void upload(String label, UploadSlice src, BufferSlice dst) {
        if (src.slice().bytes() != dst.bytes()) throw new IllegalArgumentException(label);
        steps.add(new TransferOp(label, src.slice(), dst, null, 0, false));
    }

    public void upload(String label, UploadSlice src, ImageRegion dst) {
        steps.add(new TransferOp(label, src.slice(), null, dst, 0, false));
    }

    public void fill(String label, BufferSlice dst, int value) {
        if ((dst.offset() | dst.bytes()) % 4 != 0) throw new IllegalArgumentException("填充必须按四字节对齐");
        steps.add(new TransferOp(label, null, dst, null, value, false));
    }

    public void build(String label, AccelerationStructure target, Buffer input, Buffer scratch, int count, boolean update) {
        if (count < 0 || count > target.capacity() || input.desc.bytes() < target.inputBytes(count) ||
                scratch.desc.bytes() < target.scratchCapacity() ||
                (update && target.bottoms.length == 0)) throw new IllegalArgumentException(label);
        steps.add(new Build(label, target, input, scratch, count, update));
    }

    public void compute(String label, KernelCall call, Groups groups) {
        steps.add(new Dispatch(label, call, groups, null));
    }

    public void indirect(String label, KernelCall call, BufferSlice command) {
        if (command.bytes() != 12 || command.offset() % 4 != 0) throw new IllegalArgumentException("间接命令范围错误");
        steps.add(new Dispatch(label, call, null, command));
    }

    public void graphics(String label, RenderingInfo target, DrawList draws) {
        steps.add(new Graphics(label, target, draws));
    }

    public void readback(String label, CopySource src, ReadbackSlice dst) {
        if (src.buffer != null && src.buffer.bytes() != dst.slice().bytes()) throw new IllegalArgumentException(label);
        steps.add(new TransferOp(label, src.buffer, dst.slice(), src.image, 0, true));
    }

    public void acquireExternal(ImageView image, ExternalSync sync) {
        if (sync.waitSemaphore() != 0) steps.add(new External("External.acquire", image, true));
    }

    public void releaseExternal(ImageView image, ExternalSync sync) {
        if (sync.signalSemaphore() != 0) steps.add(new External("External.release", image, false));
    }
}
