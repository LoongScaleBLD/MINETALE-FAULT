package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtResources.*;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;

public final class ShadowPass {
    private enum BinMode { COUNT, FILL }
    // 两条间接命令的第四个字分别保留体数和溢出标志。
    private static final ByteBuffer HEADER = ByteBuffer.allocate(32).order(ByteOrder.nativeOrder()).putInt(4, 1).putInt(8, 1);

    public Shadows update(PlanContext p, SceneDelta delta) {
        var trace = p.frame.trace();
        if (delta.trace()) {
            resetGrid(p, trace);
            if (trace.layout().shadowLights() > 0) {
                emitFaces(p, p.frame.scene().actors().instances(), trace.layout().shadowLights());
                bin(p, BinMode.COUNT);
                allocateReferences(p, trace.layout().cells());
                bin(p, BinMode.FILL);
                if (!p.frame.scene().geometry().allOpaque()) {
                    var split = p.kernel("shadow/partition.comp", p.grid());
                    split.bindings().storage(step(24), trace.buffer().slice(), READ_WRITE);
                    p.plan.compute("Shadow.partition", split, new Groups(4096, 1, 1));
                }
            }
        }
        return new Shadows(trace);
    }

    private void resetGrid(PlanContext p, TraceStorage trace) {
        p.plan.upload("Shadow.header", p.slot.transfers.stage(HEADER, 4), trace.buffer().slice(0, 32));
        if (trace.layout().shadowLights() > 0) {
            var scratch = trace.layout().gridScratch();
            p.plan.fill("Shadow.clear", trace.buffer().slice(scratch.offset(), scratch.bytes()), 0);
        }
    }

    private void emitFaces(PlanContext p, int instances, int shadowLights) {
        if (instances == 0) return;
        int groups = Math.ceilDiv(Math.multiplyExact(instances, 6), 64);
        int x = Math.min(groups, 65535);
        var call = p.kernel("shadow/shadow_faces.comp", p.grid());
        call.bindings().storage(step(24), p.frame.trace().buffer().slice(), READ_WRITE);
        p.plan.compute("Shadow.faces", call, new Groups(x, shadowLights, Math.ceilDiv(groups, x)));
    }

    private void bin(PlanContext p, BinMode mode) {
        boolean fill = mode == BinMode.FILL;
        var trace = p.frame.trace();
        var grid = p.grid().words();
        var call = p.kernel("shadow/shadow_bins.comp", new PushData(grid[0], grid[1], fill ? 1 : 0));
        call.bindings().storage(step(24), trace.buffer().slice(), READ_WRITE);
        p.plan.indirect(fill ? "Shadow.fill" : "Shadow.count", call, trace.command(0));
    }

    private void allocateReferences(PlanContext p, long cells) {
        var call = p.kernel("shadow/shadow_allocate.comp", p.grid());
        call.bindings().storage(step(24), p.frame.trace().buffer().slice(), READ_WRITE);
        p.plan.compute("Shadow.allocate", call, new Groups(Math.toIntExact(Math.ceilDiv(cells, 128)), 1, 1));
    }
}
