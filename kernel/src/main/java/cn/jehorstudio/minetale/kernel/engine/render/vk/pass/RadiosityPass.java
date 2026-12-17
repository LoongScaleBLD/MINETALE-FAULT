package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtResources.*;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;

public final class RadiosityPass {
    private static final PushData SIZE = new PushData(RADIOSITY_SIZE);
    private static final int GROUPS = RADIOSITY_SIZE / 4;

    public IndirectLight update(PlanContext p, SceneDelta delta) {
        boolean enabled = p.options.radiosity() && p.frame.scene().actors().count() > 0;
        if (enabled && delta.relight()) {
            if (delta.geometry()) bakeModels(p);
            if (delta.rebuild()) {
                clearCells(p);
                inject(p);
            }
            light(p);
            transfer(p);
        }
        return new IndirectLight(enabled ? RADIOSITY_SIZE : 0, p.lighting.irradiance());
    }

    private void bakeModels(PlanContext p) {
        var call = p.kernel("radiosity/radiosity_model.comp", PushData.NONE);
        call.bindings().storage(step(27), p.frame.buffers().patches().slice(), WRITE);
        p.plan.compute("Radiosity.bake", call, new Groups(Math.min(p.frame.scene().geometry().modelCount(), 65535), 6, 1));
    }

    private void clearCells(PlanContext p) {
        long bytes = 42L * RADIOSITY_SIZE * RADIOSITY_SIZE * RADIOSITY_SIZE * 4;
        p.plan.fill("Radiosity.clear", p.frame.buffers().cells().slice(0, bytes), 0);
    }

    private void inject(PlanContext p) {
        var call = p.kernel("radiosity/radiosity_inject.comp", SIZE);
        call.bindings().storage(step(26), p.frame.buffers().cells().slice(), READ_WRITE);
        call.bindings().storage(step(27), p.frame.buffers().patches().slice(), READ);
        p.plan.compute("Radiosity.inject", call, new Groups(64, Math.min(p.frame.scene().actors().count(), 65535), 1));
    }

    private void light(PlanContext p) {
        var call = p.kernel("radiosity/radiosity_light.comp", SIZE);
        call.bindings().storage(step(26), p.frame.buffers().cells().slice(), READ_WRITE);
        p.plan.compute("Radiosity.light", call, new Groups(GROUPS, GROUPS, GROUPS));
    }

    private void transfer(PlanContext p) {
        var call = p.kernel("radiosity/radiosity_transfer.comp", SIZE);
        call.bindings().storage(step(26), p.frame.buffers().cells().slice(), READ);
        call.bindings().image(step(16), p.lighting.irradiance(), WRITE);
        p.plan.compute("Radiosity.transfer", call, new Groups(GROUPS, GROUPS, GROUPS * 6));
    }
}
