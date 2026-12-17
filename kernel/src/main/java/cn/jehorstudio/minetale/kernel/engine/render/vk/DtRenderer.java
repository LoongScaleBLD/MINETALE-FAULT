package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.FrameInput;
import cn.jehorstudio.minetale.kernel.engine.render.PlayAssets;
import cn.jehorstudio.minetale.kernel.engine.render.display.FrameId;
import cn.jehorstudio.minetale.kernel.engine.vulkan.*;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Optional;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtDeviceValidator.DtRenderPlan;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FrameDiagnostics.FrameReport;

/** 所有原生录制、提交、资源发布和退役都由同一渲染线程调用 */
public final class DtRenderer implements AutoCloseable {
    public sealed interface RenderResult permits Submitted, Deferred {}
    public record Submitted(FrameId id, long serial) implements RenderResult {}
    public enum Reason { FRAME_SLOT, OUTPUT, MINIMIZED }
    public record Deferred(Reason reason) implements RenderResult {}

    private final VulkanDevice device;
    private final PlayAssets assets;
    private final FrameRing ring;
    private final ScenePacker packer;
    private final DtResources resources;
    private final DtSchedule schedule;
    private final PlanCompiler compiler = new PlanCompiler();
    private final Recorder recorder;
    private final OutputPool outputs;
    private final ArrayDeque<FrameReport> reports = new ArrayDeque<>();
    private long completed;

    private DtRenderer(VulkanDevice device, PlayAssets assets, DtRenderPlan config, OutputPool outputs) {
        this.device = device;
        this.assets = assets;
        this.outputs = outputs;
        packer = new ScenePacker();
        resources = new DtResources(config, device.memory());
        schedule = new DtSchedule(device, config);
        recorder = new Recorder(device);
        ring = new FrameRing(device);
    }

    public static DtRenderer open(VulkanDevice device, PlayAssets assets, DtRenderPlan config, OutputPool outputs) {
        return new DtRenderer(device, assets, config, outputs);
    }

    public RenderResult render(FrameInput input, CaptureRequest capture) {
        pollCompleted();
        outputs.configure(device, input.extent());
        if (input.extent().empty()) return new Deferred(Reason.MINIMIZED);
        var acquired = ring.tryAcquire(completed);
        if (acquired.isEmpty()) {
            device.queue().await(ring.oldest(), Duration.ofMillis(1));
            return new Deferred(Reason.FRAME_SLOT);
        }
        var slot = acquired.get();
        var lease = outputs.tryAcquire();
        if (lease.isEmpty()) {
            ring.cancel(slot);
            return new Deferred(Reason.OUTPUT);
        }
        var output = lease.get();
        DtResources.PreparedFrame frame = null;
        boolean submitted = false;
        try {
            long begin = System.nanoTime();
            var scene = packer.pack(input, assets);
            frame = resources.prepare(scene, output);
            var plan = schedule.plan(frame, capture, slot);
            long prepared = System.nanoTime();
            var compiled = compiler.compile(plan, compiler.lastSubmitted());
            if (Boolean.getBoolean("dt.dumpPlan")) System.out.print(slot.diagnostics.describe(compiled));
            var recorded = recorder.record(slot, compiled);
            long serial = device.queue().submit(recorded, output.sync());
            submitted = true;
            slot.diagnostics.cpu(prepared - begin, System.nanoTime() - prepared);
            ring.submitted(slot, serial);
            compiler.commit(compiled, serial);
            resources.commit(frame);
            schedule.commit(frame);
            outputs.publish(output, serial);
            return new Submitted(output.id(), serial);
        } finally {
            if (!submitted) {
                if (frame != null) resources.discard(frame);
                outputs.cancel(output);
                ring.cancel(slot);
            }
        }
    }

    public void pollCompleted() {
        completed = device.queue().completed();
        ring.poll(completed, report -> {
            if (reports.size() == 1024) reports.removeFirst();
            reports.addLast(report);
        });
        outputs.collect(completed);
        device.memory().collect(completed);
    }

    public Optional<FrameReport> pollReport() { return Optional.ofNullable(reports.pollFirst()); }

    public void drain() {
        if (device.queue().await(device.queue().lastSubmitted(), Duration.ofSeconds(30)) == SubmissionQueue.WaitResult.TIMEOUT) {
            throw new IllegalStateException("等待渲染队列超时");
        }
        pollCompleted();
    }

    @Override
    public void close() {
        var result = device.queue().awaitForClose(Duration.ofSeconds(30));
        try (resources; schedule; ring; outputs) {
            // 设备丢失时只拆除对象，禁止读取查询池或映射的回读数据
            SubmissionQueue.checkClose(result);
            pollCompleted();
        } finally {
            device.memory().collect(completed);
        }
    }
}
