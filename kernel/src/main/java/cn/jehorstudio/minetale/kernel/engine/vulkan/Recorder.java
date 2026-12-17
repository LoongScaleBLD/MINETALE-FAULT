package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FrameRing.FrameSlot;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary.PipelineLayout;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.PlanCompiler.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.SubmissionQueue.RecordedFrame;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanInstance.check;
import static org.lwjgl.vulkan.VK13.*;

public final class Recorder {
    private final int family;
    private VkCommandBuffer cmd;
    private DescriptorArena descriptors;
    private long pipeline;
    private Bindings bound;

    public Recorder(VulkanDevice device) { family = device.queue().family(); }

    public RecordedFrame record(FrameSlot slot, CompiledPlan plan) {
        slot.transfers.flushUploads();
        cmd = slot.command;
        descriptors = slot.descriptors;
        pipeline = 0;
        bound = null;
        try (var stack = MemoryStack.stackPush()) {
            var info = VkCommandBufferBeginInfo.calloc(stack).sType$Default().flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
            check(vkBeginCommandBuffer(cmd, info), "vkBeginCommandBuffer");
            slot.diagnostics.begin(cmd, plan.steps().size());
            for (var item : plan.steps()) {
                var step = item.step();
                slot.diagnostics.beginStep(cmd, step.label());
                barrier(item.before());
                switch (step) {
                    case Dispatch d -> {
                        if (d.indirect() == null) dispatch(d.call(), d.groups());
                        else dispatchIndirect(d.call(), d.indirect());
                    }
                    case Build build -> build.target().record(cmd, build);
                    case Graphics g -> draw(g.target(), g.draws());
                    case TransferOp op -> transfer(op);
                    case External ignored -> { /* 所有权和布局已由屏障处理。 */ }
                }
                barrier(item.after());
                slot.diagnostics.endStep(cmd);
            }
            slot.diagnostics.end(cmd);
            check(vkEndCommandBuffer(cmd), "vkEndCommandBuffer");
            return new RecordedFrame(cmd, plan.resources());
        } finally {
            cmd = null;
            descriptors = null;
            bound = null;
        }
    }

    private void barrier(DependencyBatch batch) {
        if (batch.barriers().isEmpty()) return;
        int bufferCount = 0;
        for (var b : batch.barriers()) if (b.resource() instanceof Buffer) ++bufferCount;
        int imageCount = batch.barriers().size() - bufferCount;
        try (var stack = MemoryStack.stackPush()) {
            var info = VkDependencyInfo.calloc(stack).sType$Default();
            var buffers = bufferCount == 0 ? null : VkBufferMemoryBarrier2.calloc(bufferCount, stack);
            var images = imageCount == 0 ? null : VkImageMemoryBarrier2.calloc(imageCount, stack);
            for (var b : batch.barriers()) {
                if (b.resource() instanceof Buffer buffer) {
                    buffers.get(--bufferCount).sType$Default().buffer(buffer.handle).offset(b.start()).size(b.end() - b.start())
                            .srcStageMask(b.srcStage()).srcAccessMask(b.srcAccess()).dstStageMask(b.dstStage()).dstAccessMask(b.dstAccess())
                            .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED);
                } else {
                    var image = (Image) b.resource();
                    boolean owner = b.srcFamily() != b.dstFamily();
                    var item = images.get(--imageCount).sType$Default().image(image.handle)
                            .srcStageMask(b.srcStage()).srcAccessMask(b.srcAccess()).dstStageMask(b.dstStage()).dstAccessMask(b.dstAccess())
                            .srcQueueFamilyIndex(owner && b.srcFamily() == VK_QUEUE_FAMILY_IGNORED ? family : b.srcFamily())
                            .dstQueueFamilyIndex(owner && b.dstFamily() == VK_QUEUE_FAMILY_IGNORED ? family : b.dstFamily())
                            .oldLayout(b.oldLayout()).newLayout(b.newLayout());
                    item.subresourceRange().set(image.desc.aspect(), (int) b.start(), (int) (b.end() - b.start()), 0, image.desc.layers());
                }
            }
            vkCmdPipelineBarrier2(cmd, info.pBufferMemoryBarriers(buffers).pImageMemoryBarriers(images));
        }
    }

    private void bind(int point, long handle, PipelineLayout layout, Bindings bindings, PushData constants) {
        if (pipeline != handle) {
            vkCmdBindPipeline(cmd, point, handle);
            pipeline = handle;
            bound = null;
        }
        if (bindings != bound && layout.sets.length > 0) {
            long[] sets = descriptors.resolve(layout, bindings).sets();
            vkCmdBindDescriptorSets(cmd, point, layout.handle, 0, sets, null);
            bound = bindings;
        }
        if (layout.pushBytes != 0) {
            if (constants.words().length * 4 != layout.pushBytes) throw new IllegalArgumentException("推送常量长度应为 " + layout.pushBytes);
            vkCmdPushConstants(cmd, layout.handle, layout.pushStages, 0, constants.words());
        }
    }

    private void bind(KernelCall call) {
        bind(VK_PIPELINE_BIND_POINT_COMPUTE, call.pipeline().handle(), call.pipeline().layout(), call.bindings(), call.constants());
    }

    private void dispatch(KernelCall call, Groups groups) {
        bind(call);
        vkCmdDispatch(cmd, groups.x(), groups.y(), groups.z());
    }

    private void dispatchIndirect(KernelCall call, BufferSlice command) {
        bind(call);
        vkCmdDispatchIndirect(cmd, command.buffer().handle, command.offset());
    }

    private void draw(RenderingInfo target, DrawList draws) {
        try (var stack = MemoryStack.stackPush()) {
            int w = target.extent().width(), h = target.extent().height();
            var colors = VkRenderingAttachmentInfo.calloc(target.colors().size(), stack);
            for (int i = 0; i < colors.capacity(); ++i) {
                var color = target.colors().get(i);
                var attachment = colors.get(i).sType$Default().imageView(color.view().handle())
                        .imageLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).loadOp(color.load()).storeOp(color.store());
                attachment.clearValue().color().uint32(0, color.clearR()).uint32(1, color.clearG())
                        .uint32(2, color.clearB()).uint32(3, color.clearA());
            }
            var rendering = VkRenderingInfo.calloc(stack).sType$Default().layerCount(1).pColorAttachments(colors);
            rendering.renderArea().extent().set(w, h);
            if (target.tests() != null) {
                var test = target.tests();
                var attachment = VkRenderingAttachmentInfo.calloc(stack).sType$Default().imageView(test.view().handle())
                        .imageLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL).loadOp(test.load()).storeOp(test.store());
                attachment.clearValue().depthStencil().set(test.depth(), test.stencil());
                rendering.pDepthAttachment(attachment).pStencilAttachment(attachment);
            }
            vkCmdBeginRendering(cmd, rendering);
            var viewport = VkViewport.calloc(1, stack).width(w).height(h).maxDepth(1);
            var scissor = VkRect2D.calloc(1, stack);
            scissor.extent().set(w, h);
            vkCmdSetViewport(cmd, 0, viewport);
            vkCmdSetScissor(cmd, 0, scissor);
            for (var draw : draws) {
                bind(VK_PIPELINE_BIND_POINT_GRAPHICS, draw.pipeline().handle(), draw.pipeline().layout(),
                        draw.bindings(), draw.constants());
                vkCmdDraw(cmd, draw.vertices(), draw.instances(), draw.firstVertex(), draw.firstInstance());
            }
            vkCmdEndRendering(cmd);
        }
    }

    private void transfer(TransferOp op) {
        try (var stack = MemoryStack.stackPush()) {
            var src = op.source();
            var dst = op.dest();
            if (op.image() != null) {
                var image = op.image().view().image();
                var desc = image.desc;
                int mip = op.image().mip();
                var region = VkBufferImageCopy.calloc(1, stack).bufferOffset(op.readback() ? dst.offset() : src.offset());
                region.imageSubresource().set(desc.aspect(), mip, 0, desc.layers());
                region.imageExtent().set(Math.max(1, desc.width() >> mip), Math.max(1, desc.height() >> mip), Math.max(1, desc.depth() >> mip));
                if (op.readback()) vkCmdCopyImageToBuffer(cmd, image.handle, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, dst.buffer().handle, region);
                else vkCmdCopyBufferToImage(cmd, src.buffer().handle, image.handle, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, region);
            } else if (src == null) {
                vkCmdFillBuffer(cmd, dst.buffer().handle, dst.offset(), dst.bytes(), op.value());
            } else {
                var copy = VkBufferCopy.calloc(1, stack).srcOffset(src.offset()).dstOffset(dst.offset()).size(dst.bytes());
                vkCmdCopyBuffer(cmd, src.buffer().handle, dst.buffer().handle, copy);
            }
        }
    }
}
