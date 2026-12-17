package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;
import cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.ImageView;
import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;
import cn.jehorstudio.minetale.kernel.engine.render.vk.TraceLayout;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;

public final class SurfacePass {
    public ImageView reflect(PlanContext p, SurfaceInputs inputs) {
        if (!p.options.trace()) return null;
        var target = p.screen.reflection();
        var commands = select(p, extent(target));
        shade(p, inputs, target, commands, null, false, false);
        return target;
    }

    private DispatchPair select(PlanContext p, Extent target) {
        var trace = p.frame.trace();
        var size = groups(target);
        var data = new PushData(size.x(), size.y(), 1, 0, trace.layout().faceSize(), trace.layout().shadowLights());
        var call = p.kernel("surface_shading/select_primary.comp", data);
        call.bindings().storage(step(24), trace.buffer().slice(), READ_WRITE);
        p.plan.compute("Surface.select", call, new Groups(1, 1, 1));
        return new DispatchPair(trace.command(0), trace.command(1));
    }

    private static String lighting(PlanContext p, boolean regular) {
        String name = p.frame.scene().lights().areas() == 0 ? "" : "+AREA_LIGHTING";
        return regular ? name + "+VOLUMES_ONLY" : name;
    }

    private KernelCall shadingCall(PlanContext p, SurfaceInputs inputs, ImageView target, ImageView reflection,
                                   String variant, boolean writeTiles) {
        boolean main = target == p.screen.primary();
        var call = p.kernel(variant, p.shading(main));
        var b = call.bindings();
        p.surface(b, inputs, writeTiles);
        b.image(step(16), target, WRITE);
        if (main && p.options.dtaa()) {
            b.sampled(step(14), p.lighting.fog(), p.tables.nearest());
        }
        var hits = p.screen.reflectionFace();
        if (hits != null) {
            if (b.has(step(5))) b.sampled(step(5), inputs.geometry().faceEdges(), p.tables.nearest());
            if (main) b.sampled(step(6), hits, p.tables.nearest());
            else b.image(step(17), hits, WRITE);
        }
        if (b.has(step(8))) b.sampled(step(8), reflection, hits == null ? p.tables.nearest() : p.tables.linear());
        return call;
    }

    private void shade(PlanContext p, SurfaceInputs inputs, ImageView target, DispatchPair commands, ImageView reflection,
                       boolean queued, boolean lightMasks) {
        boolean main = target == p.screen.primary();
        String name = main ? "Primary" : "Reflection";
        String path = "surface_shading/shade.comp" + (main ? "+PRIMARY" : "");
        if (main && p.options.trace()) path += p.options.smaa() ? "+REFLECTION+FILTERED_REFLECTION" : "+REFLECTION";
        for (int mode = 0; mode < 2; ++mode) {
            boolean regular = mode == 0;
            String variant = path + lighting(p, regular);
            if (main && p.options.dtaa()) variant += "+DTAA";
            if (!main && regular && p.frame.scene().lights().areas() == 0 && p.frame.scene().geometry().allOpaque()) {
                variant += "+OPAQUE_REFLECTION";
            }
            if (p.screen.reflectionFace() != null) {
                variant += p.screen.stride() == 1f ? "+MIRROR+NATIVE" : "+MIRROR";
            }
            if (regular && queued) variant += "+QUEUED";
            if (!regular && lightMasks) variant += "+LIGHT_TILES";
            var call = shadingCall(p, inputs, target, reflection, variant, false);
            p.plan.indirect(name + (regular ? ".regular" : ".fallback"), call, regular ? commands.regular() : commands.fallback());
        }
    }

    private boolean buildLightMasks(PlanContext p, SurfaceInputs inputs, ImageView target) {
        var lights = p.frame.scene().lights();
        int count = lights.pointEnd() + lights.areas();
        var trace = inputs.shadows().trace();
        // 小场景直接走现有着色变体。灯表放不下时顺序计算所有灯
        if (count <= TraceLayout.SHADOW_LIGHTS ||
                !trace.layout().fitsLightMasks(target.width(), target.height(), count)) return false;
        var call = p.kernel("surface_shading/light_tiles.comp", PushData.NONE);
        var b = call.bindings();
        b.sampled(step(4), inputs.geometry().depth(), p.tables.nearest());
        b.sampled(step(7), inputs.geometry().geometric(), p.tables.nearest());
        b.storage(step(24), trace.buffer().slice(), READ_WRITE);
        p.plan.compute("Lights.bin", call, new Groups(
                Math.ceilDiv(target.width(), TraceLayout.LIGHT_TILE_SIZE),
                Math.ceilDiv(target.height(), TraceLayout.LIGHT_TILE_SIZE),
                Math.ceilDiv(count, TraceLayout.LIGHTS_PER_MASK)));
        return true;
    }

    private boolean useTiles(PlanContext p, ImageView target) {
        var lights = p.frame.scene().lights();
        var layout = p.frame.trace().layout();
        if (p.screen.reflectionFace() == null || p.screen.stride() != 2f ||
                lights.pointEnd() + lights.areas() > layout.shadowLights()) return false;
        // 小视口和密集镂空模型的补算成本较高，按每个 Box 与光源组合可摊到的像素数估计
        // 全不透明场景跳过镂空测试，也无需细分方向格
        long pixels = (long) target.width() * target.height();
        long pairs = (long) p.frame.scene().actors().instances() * Math.max(1, layout.shadowLights());
        // 面光块在窄半影和接触处会回到逐像素。几何投影密集时省去第一次判断。
        if (lights.areas() > 0 && pixels < 2048L * pairs) return false;
        return pixels >= 786432 && (p.frame.scene().geometry().allOpaque() || pixels >= 64L * pairs)
                && layout.fitsTiles(target.width(), target.height());
    }

    public ImageView primary(PlanContext p, SurfaceInputs inputs, ImageView reflection) {
        var commands = select(p, p.screen.extent());
        var target = p.screen.primary();
        boolean tiled = useTiles(p, target);
        if (tiled) {
            var trace = p.frame.trace();
            var header = trace.layout().tileHeader();
            p.plan.fill("Primary.clear", trace.buffer().slice(header.offset(), header.bytes()), 0);
            var call = shadingCall(p, inputs, target, reflection,
                    "surface_shading/shade.comp+PRIMARY+REFLECTION" + lighting(p, true) + "+DTAA+MIRROR+COARSE", true);
            p.plan.compute("Primary.tiles", call, new Groups(Math.ceilDiv(target.width() + 2, 16),
                    Math.ceilDiv(target.height() + 2, 16), 1));
            // 退化几何或阴影池溢出时，分块着色检查原命令并退出，保留完整回退命令
            commands = new DispatchPair(trace.buffer().slice(header.offset(), 12), commands.fallback());
        }
        boolean lightMasks = !tiled && buildLightMasks(p, inputs, target);
        shade(p, inputs, target, commands, reflection, tiled, lightMasks);
        return target;
    }
}
