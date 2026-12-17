package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;
import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtResources.*;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;

public final class LbvhPass {
    private static final int GROUP = 128;
    private record KeyRange(int offset) {}

    public void build(PlanContext p) {
        int count = p.frame.scene().actors().instances();
        if (count < 512) buildSmall(p, count);
        else {
            int groups = Math.ceilDiv(count, GROUP);
            copyLeaves(p, groups);
            reduceCenters(p);
            sortMortonBlocks(p, groups);
            var sorted = new KeyRange(0);
            for (int span = GROUP; span < count; span *= 2) sorted = merge(p, sorted, span);
            summarizeLeaves(p, sorted);
            buildTopology(p, sorted);
            linkSuccessors(p);
        }
    }

    private void stage(PlanContext p, String label, int stage, int groups, int offset, int span) {
        var pipeline = p.pipelines.compute(shader("lbvh/build.comp"));
        var bindings = p.bindings(pipeline.layout(), true);
        bindings.storage(step(25), p.frame.buffers().world().workspace().slice(), READ_WRITE);
        var data = new PushData(p.frame.scene().actors().instances(), stage, offset, span);
        int x = Math.min(65535, groups);
        p.plan.compute("LBVH." + label, new KernelCall(pipeline, bindings, data), new Groups(x, Math.ceilDiv(groups, x), 1));
    }

    private void buildSmall(PlanContext p, int instances) { stage(p, "small", 0, 1, 0, 0); }
    private void copyLeaves(PlanContext p, int groups) { stage(p, "copyLeaves", 1, groups, 0, 0); }
    private void reduceCenters(PlanContext p) { stage(p, "reduceCenters", 2, 1, 0, 0); }
    private void sortMortonBlocks(PlanContext p, int groups) { stage(p, "sortMortonBlocks", 3, groups, 0, 0); }

    private int groups(PlanContext p) { return Math.ceilDiv(p.frame.scene().actors().instances(), GROUP); }

    private KeyRange merge(PlanContext p, KeyRange input, int span) {
        stage(p, "merge." + span, 4, groups(p), input.offset, span);
        return new KeyRange(p.frame.scene().actors().instances() - input.offset);
    }

    private void summarizeLeaves(PlanContext p, KeyRange sorted) { stage(p, "summarize", 5, groups(p), sorted.offset, 0); }
    private void buildTopology(PlanContext p, KeyRange sorted) { stage(p, "topology", 6, groups(p), sorted.offset, 0); }
    private void linkSuccessors(PlanContext p) { stage(p, "links", 7, groups(p), 0, 0); }

    public void reflectionBounds(PlanContext p, GBuffer geometry) {
        var call = p.kernel("lbvh/reflection_bounds.comp", p.grid());
        p.geometry(call.bindings(), geometry);
        call.bindings().storage(step(24), p.frame.trace().buffer().slice(), READ_WRITE);
        var tiles = PlanContext.groups(p.screen.extent());
        p.plan.compute("Reflection.bounds", call, PlanContext.groups(new Extent(tiles.x(), tiles.y())));
    }
}
