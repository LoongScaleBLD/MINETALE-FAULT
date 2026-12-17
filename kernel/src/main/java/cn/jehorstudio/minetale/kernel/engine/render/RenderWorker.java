package cn.jehorstudio.minetale.kernel.engine.render;

import cn.jehorstudio.minetale.kernel.engine.render.data.SnapshotQueue;
import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import cn.jehorstudio.minetale.kernel.engine.render.vk.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.*;
import cn.jehorstudio.minetale.kernel.timeline.RenderClock;

import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;

public final class RenderWorker {
    private final SnapshotQueue snapshots;
    private final RenderClock clock;
    private final CompletableFuture<DisplaySession> startup = new CompletableFuture<>();
    private final CompletableFuture<Void> stopped = new CompletableFuture<>();
    private DisplaySession session;

    public RenderWorker(SnapshotQueue snapshots, RenderClock clock) {
        this.snapshots = snapshots;
        this.clock = clock;
    }

    public DisplaySession start(PlayAssets assets, DisplayTarget target, RenderOptions options, Extent initialSize) {
        Thread thread = new Thread(() -> run(assets, target, options), "MINETALE-DT-Render");
        session = new DisplaySession(thread, initialSize);
        thread.start();
        try {
            return startup.join();
        } catch (CompletionException error) {
            session.checkFailure();
            throw error;
        }
    }

    public void requestFrame() { session.requestFrame(); }
    public void resize(Extent extent) { session.resize(extent); }
    public void requestStop() { if (session != null) session.requestStop(); }
    public CompletionStage<Void> stopped() { return stopped; }

    private void run(PlayAssets assets, DisplayTarget target, RenderOptions options) {
        try (var instance = VulkanInstance.open()) {
            var validator = new DtDeviceValidator(new DeviceQuery());
            var plan = validator.requireCompatible(instance, target, options);
            var atlas = assets.atlas().base().albedo();
            int max = plan.render().limits().image2D();
            if (atlas.getWidth() > max || atlas.getHeight() > max) {
                throw new GpuCompatibilityException(target.device(), GpuCompatibilityException.CheckStage.FORMAT,
                        "材质图集边长", max, atlas.getWidth() + "×" + atlas.getHeight());
            }
            var outputs = new SharedOutputPool(session, target, validator, plan);
            try (var device = VulkanDevice.open(plan.device());
                 var renderer = DtRenderer.open(device, assets, plan.render(), outputs)) {
                try {
                    outputs.configure(device, session.extent());
                    startup.complete(session);
                    renderLoop(device, renderer, outputs);
                } catch (Throwable error) {
                    if (startup.isDone()) session.fail(error);
                    throw error;
                }
            }
        } catch (Throwable error) {
            if (!startup.isDone() && !(error instanceof GpuCompatibilityException)) {
                error = new GpuCompatibilityException(target.device(), GpuCompatibilityException.CheckStage.DEVICE,
                        "创建渲染设备", "Vulkan 1.3", error);
            }
            session.fail(error);
            startup.completeExceptionally(error);
        } finally {
            session.endPublication();
            stopped.complete(null);
        }
    }

    private void renderLoop(VulkanDevice device, DtRenderer renderer, SharedOutputPool outputs) {
        long consumed = 0, previousFrame = 0;
        while (!session.stopping()) {
            renderer.pollCompleted();
            var size = session.extent();
            outputs.configure(device, size);
            long request = session.requests();
            if (request == consumed || size.empty() || !outputs.available()) {
                if (outputs.waitingForTimeline()) LockSupport.parkNanos(100_000);
                else LockSupport.park();
                continue;
            }
            var pair = snapshots.latest();
            if (pair.current() == null) {
                LockSupport.park();
                continue;
            }
            long now = System.nanoTime();
            float alpha = pair.alpha(now);
            var result = renderer.render(new FrameInput(pair.previous(), pair.current(), alpha, size), CaptureRequest.NONE);
            if (result instanceof DtRenderer.Submitted) {
                clock.advanceFrame(alpha, previousFrame == 0 ? 0 : (now - previousFrame) / 1_000_000_000.0);
                consumed = request;
                previousFrame = now;
            }
        }
    }
}
