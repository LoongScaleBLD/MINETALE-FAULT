package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;
import cn.jehorstudio.minetale.kernel.engine.render.vk.ScenePacker;
import cn.jehorstudio.minetale.kernel.engine.render.vk.ScenePacker.FogData;
import cn.jehorstudio.minetale.kernel.engine.render.vk.ScenePacker.LightData;
import cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.ImageView;

import java.util.Arrays;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.TraceLayout.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.PushData.bits;

/** 每帧把遮挡面投影到极平面，沿相机视线求散射积分，在覆盖率突变处单独求积 */
public final class FogPass {
    // 多灯的大画幅能摊薄一次额外的全屏分类。每组按固定步长从任务列表继续取下一批。
    private static final long SPARSE_PIXELS = 2560L * 1440;
    private static final int SPARSE_GROUPS = 4096;

    public ImageView integrate(PlanContext p, SurfaceInputs inputs, FogData fog) {
        var target = p.lighting.fog();
        if (!fog.enabled()) return target;

        var scene = p.frame.scene();
        int boxes = scene.actors().instances();
        int lamps = scene.lights().pointEnd() + scene.lights().areas();
        // 单字打包两个坐标。限制尺寸也保证整帧回退时补齐到组边界的线程数不会溢出
        boolean sparse = lamps >= 2 && (long) target.width() * target.height() >= SPARSE_PIXELS
                && target.width() <= 32768 && target.height() <= 32768;
        var grid = fogGrid(lamps, boxes, sparse ? (long) target.width() * target.height() : 0);
        int[] sources = selectLights(scene.lights(), grid.lights());
        if (grid.lights() > 0 || sparse) {
            var trace = p.frame.trace();
            var counters = grid.counters();
            p.plan.fill("Fog.clear", trace.buffer().slice(counters.offset(), counters.bytes()), 0);
        }
        if (grid.lights() > 0) project(p, boxes, grid, sources);

        var data = parameters(sources, bits(fog.red()), bits(fog.green()), bits(fog.blue()), bits(fog.density()),
                bits(fog.anisotropy()), inputs.indirect().size(), grid.lights(), bits(ScenePacker.FAR_CLIP),
                grid.references());
        // 按最坏情况估算，每个盒的六个面都可能落在同一扇区。容量足够时可完全省去查询回退。
        String variant = switch (grid.coversAll(lamps, boxes) ? lamps : 0) {
            case 1 -> "+SINGLE_LIGHT";
            case 2 -> "+TWO_LIGHTS";
            default -> "";
        };
        var samples = p.lighting.fogSamples();
        var scatter = integration(p, inputs, data, "scatter.comp" + variant);
        scatter.bindings().image(step(16), samples, WRITE);
        p.plan.compute("Fog.scatter", scatter, groups(extent(samples)));

        if (sparse) {
            var classify = p.kernel("fog/resolve.comp+CLASSIFY", data);
            var b = classify.bindings();
            b.sampled(step(4), inputs.geometry().depth(), p.tables.nearest());
            b.sampled(step(14), samples, p.tables.nearest());
            b.image(step(16), target, WRITE);
            b.storage(step(24), p.frame.trace().buffer().slice(), READ_WRITE);
            p.plan.compute("Fog.classify", classify, groups(extent(target)));
            variant += "+SPARSE";
        }
        var resolve = integration(p, inputs, data, "resolve.comp" + variant);
        resolve.bindings().sampled(step(14), samples, p.tables.nearest());
        resolve.bindings().image(step(16), target, WRITE);
        p.plan.compute("Fog.resolve", resolve, sparse ? new Groups(SPARSE_GROUPS, 1, 1) : groups(extent(target)));
        return target;
    }

    // 投影槽不足时优先给强光。按原灯号升序提交，积分阶段能沿场景顺序单次扫描。
    private int[] selectLights(LightData lights, int count) {
        int[] sources = new int[Math.max(count, FOG_LIGHTS / 2)];
        if (count == 0) return sources;
        for (int i = 0; i < count; ++i) sources[i] = i;
        int total = lights.pointEnd() + lights.areas();
        if (total > count) {
            int weakest = weakestSlot(lights, sources, count);
            for (int i = count; i < total; ++i) {
                if (lights.peakPower(i) <= lights.peakPower(sources[weakest])) continue;
                sources[weakest] = i;
                weakest = weakestSlot(lights, sources, count);
            }
            Arrays.sort(sources, 0, count);
        }
        // 至多 16 盏时按完整灯号传递，更多灯时每字压入两个 16 位索引。
        if (count > FOG_LIGHTS / 2) {
            for (int i = 0; i < count / 2; ++i) sources[i] = sources[2*i] | (sources[2*i+1] << 16);
            if ((count & 1) != 0) sources[count/2] = sources[count-1];
        }
        return sources;
    }

    private static int weakestSlot(LightData lights, int[] sources, int count) {
        int slot = 0;
        for (int i = 1; i < count; ++i) {
            if (lights.peakPower(sources[i]) < lights.peakPower(sources[slot])) slot = i;
        }
        return slot;
    }

    private PushData parameters(int[] sources, int... header) {
        int[] words = Arrays.copyOf(header, header.length + FOG_LIGHTS / 2);
        System.arraycopy(sources, 0, words, header.length, FOG_LIGHTS / 2);
        return new PushData(words);
    }

    private void project(PlanContext p, int instances, FogGrid grid, int[] sources) {
        var trace = p.frame.trace();
        // 存储预算将总对数限制在 3 万以内，每组处理一个盒与一盏灯。
        var call = p.kernel("fog/planes.comp", parameters(sources, grid.lights(), grid.references()));
        call.bindings().storage(step(24), trace.buffer().slice(), READ_WRITE);
        p.plan.compute("Fog.project", call, new Groups(instances, grid.lights(), 1));
    }

    private KernelCall integration(PlanContext p, SurfaceInputs inputs, PushData data, String stage) {
        var call = p.kernel("fog/" + stage, data);
        var b = call.bindings();
        b.sampled(step(4), inputs.geometry().depth(), p.tables.nearest());
        b.sampled(step(12), inputs.indirect().volume(), p.tables.linear());
        b.storage(step(24), inputs.shadows().trace().buffer().slice(), READ);
        return call;
    }
}
