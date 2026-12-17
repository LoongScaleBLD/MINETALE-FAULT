package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.DeviceQuery.PhysicalDevice;
import cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.SubmissionQueue.SemaphorePair;
import cn.jehorstudio.minetale.kernel.engine.vulkan.VulkanDevice;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static cn.jehorstudio.minetale.kernel.engine.render.display.GpuCompatibilityException.CheckStage.EXPORT;
import static cn.jehorstudio.minetale.kernel.engine.render.display.OutputGeneration.SharedSlot;
import static cn.jehorstudio.minetale.kernel.engine.render.vk.DtDeviceValidator.*;

/** 共享槽只在收到宿主的归还通知后才能再次提交。第一次写入无需等待。 */
public final class SharedOutputPool implements OutputPool {
    private static final int COUNT = 3;
    private final DisplaySession session;
    private final DisplayTarget target;
    private final DtDeviceValidator validator;
    private final PhysicalDevice physical;
    private final FormatPlan formats;
    private final ImageView[] colors = new ImageView[COUNT];
    private final SemaphorePair[] sync = new SemaphorePair[COUNT];
    private final FrameId[] held = new FrameId[COUNT];
    private final boolean[] used = new boolean[COUNT];
    private VulkanDevice device;
    private OutputGeneration generation;
    private long counter, sequence, lastSerial;
    private int cursor;
    private boolean imported, retiring;

    public SharedOutputPool(DisplaySession session, DisplayTarget target, DtDeviceValidator validator, DtDevicePlan plan) {
        this.session = session;
        this.target = target;
        this.validator = validator;
        this.physical = plan.device().physical();
        this.formats = plan.render().formats();
    }

    @Override
    public void configure(VulkanDevice device, Extent extent) {
        this.device = device;
        if (session.stopping()) return;
        if (generation != null) {
            if (!retiring && !extent.equals(generation.extent())) retireGeneration(generation.generation());
            return;
        }
        if (extent.empty()) return;
        generation = exportGeneration(extent, COUNT);
        session.offer(generation);
    }

    OutputGeneration exportGeneration(Extent extent, int slotCount) {
        var desc = validator.requireSharedImage(physical, target, extent, formats);
        var exporter = new ImageExporter(device.memory(), target.sharing().kind(), desc.tiling());
        var slots = new ArrayList<SharedSlot>(slotCount);
        try {
            for (int i = 0; i < slotCount; i++) {
                var image = device.memory().allocateShared(desc);
                try {
                    colors[i] = device.memory().view(image.image());
                } catch (Throwable error) {
                    device.memory().retire(image.image());
                    throw error;
                }
                sync[i] = device.queue().binaryPair(semaphoreType(target.sharing()));
                slots.add(exporter.exportSlot(i, image, sync[i]));
            }
            return new OutputGeneration(++counter, extent, slots);
        } catch (Throwable error) {
            slots.forEach(SharedSlot::close);
            destroy();
            throw new GpuCompatibilityException(target.device(), EXPORT, "共享图和信号量", extent, error);
        }
    }

    void acceptImport(long id, DisplaySession.ImportResult result) {
        if (generation == null || id != generation.generation() || imported) throw new IllegalStateException("无效的导入确认 " + id);
        generation.close();
        if (result.failure() != null) {
            session.fail(result.failure());
            session.checkFailure();
        }
        imported = true;
    }

    void acceptRelease(FrameId id) {
        if (!id.equals(held[id.outputIndex()])) throw new IllegalStateException("重复或过期的归还 " + id);
        held[id.outputIndex()] = null;
    }

    void retireGeneration(long id) {
        if (retiring) return;
        retiring = true;
        session.retire(id);
    }

    public boolean available() {
        if (!imported || retiring || session.stopping()) return false;
        for (var owner : held) if (owner == null) return true;
        return false;
    }

    @Override
    public Optional<OutputLease> tryAcquire() {
        if (!available()) return Optional.empty();
        for (int n = 0; n < COUNT; ++n) {
            int i = (cursor + n) % COUNT;
            if (held[i] != null) continue;
            var id = new FrameId(generation.generation(), ++sequence, i);
            held[i] = id;
            return Optional.of(new OutputLease(id, colors[i], sync[i].sync(!used[i])));
        }
        return Optional.empty();
    }

    @Override
    public void publish(OutputLease lease, long serial) {
        int index = lease.id().outputIndex();
        used[index] = true;
        lastSerial = serial;
        cursor = (index + 1) % COUNT;
        session.publish(lease.id());
    }

    @Override public void cancel(OutputLease lease) { acceptRelease(lease.id()); }

    @Override
    public void collect(long completed) {
        var imported = session.pollImport();
        if (imported != null) acceptImport(imported.generation(), imported.result());
        for (var id = session.pollRelease(); id != null; id = session.pollRelease()) acceptRelease(id);
        if (retiring && session.detached(generation.generation()) && completed >= lastSerial) {
            for (var owner : held) if (owner != null) return;
            destroy();
        }
    }

    public boolean waitingForTimeline() {
        return retiring && session.detached(generation.generation());
    }

    private void destroy() {
        if (generation != null) generation.close();
        for (int i = 0; i < COUNT; ++i) {
            if (colors[i] != null) device.memory().retire(colors[i].image());
            if (sync[i] != null) sync[i].close();
            colors[i] = null;
            sync[i] = null;
            held[i] = null;
            used[i] = false;
        }
        generation = null;
        imported = retiring = false;
        lastSerial = 0;
        cursor = 0;
    }

    @Override
    public void close() {
        if (generation != null) retireGeneration(generation.generation());
        session.endPublication();
        if (generation == null) return;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!session.detached(generation.generation())) {
            if (System.nanoTime() >= deadline) throw new IllegalStateException("等待宿主拆除共享图超时");
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(100));
        }
        destroy();
    }
}
