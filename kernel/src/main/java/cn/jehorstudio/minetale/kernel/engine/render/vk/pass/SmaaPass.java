package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;
import cn.jehorstudio.minetale.kernel.engine.render.vk.DtResources.SmaaImages;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.PushData.bits;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;

public final class SmaaPass {
    public ImageView filterReflection(PlanContext p, ImageView input) {
        var images = p.screen.reflectionAA();
        weights(p, input, images, false);
        var output = p.screen.filteredReflection();
        var call = p.kernel("smaa/blend.comp+DEPTH_IN_ALPHA", PushData.NONE);
        call.bindings().sampled(step(0), input, p.tables.nearest());
        call.bindings().sampled(step(1), images.weights(), p.tables.nearest());
        call.bindings().image(step(16), output, WRITE);
        p.plan.compute("SMAA.reflection.blend", call, groups(extent(output)));
        return output;
    }

    public void filterMain(PlanContext p, ImageView input, ImageView output) {
        var images = p.screen.mainAA();
        weights(p, input, images, true);
        var pipeline = p.fullscreen("smaa/blend.frag", output);
        var bindings = p.bindings(pipeline.layout(), false);
        bindings.sampled(step(0), input, p.tables.nearest());
        bindings.sampled(step(1), images.weights(), p.tables.nearest());
        p.fullscreen("SMAA.main.blend", pipeline, bindings, PushData.NONE, output);
    }

    private void weights(PlanContext p, ImageView input, SmaaImages images, boolean display) {
        String label = display ? "SMAA.main" : "SMAA.reflection";
        var edges = images.edges();
        var call = p.kernel(display ? "smaa/edges.comp+DISPLAY" : "smaa/edges.comp", PushData.NONE);
        call.bindings().sampled(step(0), input, p.tables.nearest());
        call.bindings().image(step(16), edges, WRITE);
        p.plan.compute(label + ".edges", call, groups(extent(edges)));

        var pipeline = p.fullscreen("smaa/weights.frag", images.weights());
        var bindings = p.bindings(pipeline.layout(), false);
        bindings.sampled(step(0), edges, p.tables.linear());
        var metrics = new PushData(bits(1f / edges.width()), bits(1f / edges.height()), bits(edges.width()), bits(edges.height()));
        p.fullscreen(label + ".weights", pipeline, bindings, metrics, images.weights());
    }
}
