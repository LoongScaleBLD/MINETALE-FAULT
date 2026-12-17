package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;
import cn.jehorstudio.minetale.kernel.engine.render.vk.ScenePacker;
import cn.jehorstudio.minetale.kernel.engine.render.vk.ScenePacker.DrawBatch;
import cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings;

import java.util.ArrayList;
import java.util.List;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtResources.GBuffer;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.PushData.bits;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary.*;
import static org.lwjgl.vulkan.VK13.*;

public final class GeometryPass {
    public GBuffer rasterize(PlanContext p, List<DrawBatch> batches) {
        var target = p.screen.geometry();
        var draws = new DrawList();
        // 所有预通过完成后再写表面。同深度下首个通过模板的片元将模板清零。
        appendDepth(p, draws, batches);
        appendSurface(p, draws, batches);
        p.plan.graphics("Geometry", attachments(target), draws);
        return target;
    }

    private RenderingInfo attachments(GBuffer g) {
        var colors = new ArrayList<ColorAttachment>(5);
        for (var view : List.of(g.albedo(), g.normal(), g.depth(), g.geometric())) {
            colors.add(attachment(view, VK_ATTACHMENT_LOAD_OP_CLEAR));
        }
        if (g.faceEdges() != null) colors.add(attachment(g.faceEdges(), VK_ATTACHMENT_LOAD_OP_CLEAR));
        return new RenderingInfo(new Extent2D(g.albedo().width(), g.albedo().height()), colors,
                new DepthStencilAttachment(g.tests(), VK_ATTACHMENT_LOAD_OP_CLEAR, VK_ATTACHMENT_STORE_OP_DONT_CARE, 0f, 0));
    }

    private void appendDepth(PlanContext p, DrawList draws, List<DrawBatch> batches) { append(p, draws, batches, true); }
    private void appendSurface(PlanContext p, DrawList draws, List<DrawBatch> batches) { append(p, draws, batches, false); }

    private void append(PlanContext p, DrawList draws, List<DrawBatch> batches, boolean depth) {
        GraphicsPipeline[] pipes = new GraphicsPipeline[2];
        Bindings[] sets = new Bindings[2];
        for (var batch : batches) {
            int index = batch.opaque() ? 1 : 0;
            if (pipes[index] == null) {
                pipes[index] = pipeline(p, depth, batch.opaque());
                sets[index] = p.bindings(pipes[index].layout(), false);
            }
            draws.add(new Draw(pipes[index], sets[index], new PushData(batch.firstActor(), bits(ScenePacker.FAR_CLIP)), 4, batch.faces(), 0, 0));
        }
    }

    private GraphicsPipeline pipeline(PlanContext p, boolean depth, boolean opaque) {
        String suffix = (depth ? "+DEPTH_ONLY" : "") + (opaque ? "+OPAQUE" : "");
        if (!depth && p.options.dtaa()) suffix += "+DTAA";
        var formats = p.frame.config().formats();
        var tests = new DepthStencilState(true, depth, depth ? VK_COMPARE_OP_GREATER : VK_COMPARE_OP_GREATER_OR_EQUAL,
                true, depth ? VK_COMPARE_OP_ALWAYS : VK_COMPARE_OP_EQUAL, depth ? VK_STENCIL_OP_REPLACE : VK_STENCIL_OP_ZERO, 1);
        return p.pipelines.graphics(new GraphicsKey(shader("geometry/scene.vert" + suffix), shader("geometry/scene.frag" + suffix),
                new AttachmentFormats(formats.geometry(), formats.depthStencil()), VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP,
                // 预通过记录真实最近深度
                new RasterState(VK_CULL_MODE_BACK_BIT, VK_FRONT_FACE_CLOCKWISE, depth ? 0 : 4, depth ? 0 : 1f / 256), tests,
                new ColorState(depth ? 0 : 15), VK_SAMPLE_COUNT_1_BIT));
    }
}
