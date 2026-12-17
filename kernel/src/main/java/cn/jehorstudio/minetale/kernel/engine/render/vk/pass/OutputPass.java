package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.PushData;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.PushData.bits;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.ImageView;

public final class OutputPass {
    public void dtaa(PlanContext p, ImageView input, ImageView output) {
        var pipe = p.fullscreen("dtaa/resolve.frag", output);
        var b = p.bindings(pipe.layout(), false);
        var g = p.screen.geometry();
        b.sampled(step(0), input, p.tables.nearest());
        b.sampled(step(1), g.albedo(), p.tables.nearest());
        b.sampled(step(2), g.normal(), p.tables.nearest());
        b.sampled(step(4), g.depth(), p.tables.nearest());
        b.sampled(step(5), g.faceEdges(), p.tables.nearest());
        b.sampled(step(7), g.geometric(), p.tables.nearest());
        p.fullscreen("DTAA.resolve", pipe, b, PushData.NONE, output);
    }

    public void compose(PlanContext p, ImageView hdr, ImageView fog, ImageView output) {
        var pipe = p.fullscreen("output/output.frag", output);
        var b = p.bindings(pipe.layout(), false);
        b.sampled(step(0), hdr, p.tables.nearest());
        b.sampled(step(14), fog, p.tables.nearest());
        var params = new PushData(p.frame.scene().fog().enabled() ? 1 : 0, bits(1));
        p.fullscreen("Output", pipe, b, params, output);
    }
}
