package cn.jehorstudio.minetale.kernel.engine.render.display;

import java.util.ArrayDeque;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

/** CPU 通知只表示消息已排入相应队列, 共享图的 GPU 可见性由外部信号量决定 */
public final class DisplaySession {
    public record SharedFrame(FrameId id) {}
    public record ImportResult(Throwable failure) {
        public static final ImportResult SUCCESS = new ImportResult(null);
    }
    public record ImportAck(long generation, ImportResult result) {}

    private final Thread worker;
    private final AtomicLong requests = new AtomicLong();
    private final ArrayDeque<SharedFrame> frames = new ArrayDeque<>();
    private final ArrayDeque<FrameId> releases = new ArrayDeque<>();
    private final CompletableFuture<Void> publicationEnded = new CompletableFuture<>();
    private volatile Extent extent;
    private volatile boolean stopping;
    private volatile Throwable failure;
    private OutputGeneration pending;
    private ImportAck imported;
    private long retiring, detached;

    public DisplaySession(Thread worker, Extent initial) {
        this.worker = worker;
        this.extent = initial;
    }

    public void requestFrame() {
        requests.incrementAndGet();
        wake();
    }
    public void resize(Extent extent) {
        this.extent = extent;
        requestFrame();
    }
    public long requests() { return requests.get(); }
    public Extent extent() { return extent; }
    public void wake() { LockSupport.unpark(worker); }

    public synchronized void offer(OutputGeneration generation) {
        if (pending != null) throw new IllegalStateException("已有待导入代");
        pending = generation;
    }

    public synchronized Optional<OutputGeneration> pollGeneration() {
        var result = pending;
        pending = null;
        return Optional.ofNullable(result);
    }

    public synchronized void acknowledgeImport(long generation, ImportResult result) {
        imported = new ImportAck(generation, result);
        if (result.failure != null) fail(result.failure);
        wake();
    }

    public synchronized ImportAck pollImport() {
        var result = imported;
        imported = null;
        return result;
    }

    public synchronized void publish(FrameId id) { frames.addLast(new SharedFrame(id)); }
    public synchronized Optional<SharedFrame> pollFrame() { return Optional.ofNullable(frames.pollFirst()); }
    public synchronized void release(FrameId frame) { releases.addLast(frame); wake(); }
    public synchronized FrameId pollRelease() { return releases.pollFirst(); }

    public synchronized void retire(long generation) { retiring = generation; }
    public synchronized OptionalLong pollRetiringGeneration() {
        if (retiring == 0) return OptionalLong.empty();
        long result = retiring;
        retiring = 0;
        return OptionalLong.of(result);
    }
    public synchronized void acknowledgeDetach(long generation) {
        detached = Math.max(generation, detached);
        wake();
    }
    public synchronized boolean detached(long generation) { return detached >= generation; }

    public void requestStop() { stopping = true; wake(); }
    public boolean stopping() { return stopping; }
    public void endPublication() { publicationEnded.complete(null); }
    public void awaitEndPublication() { publicationEnded.orTimeout(30, TimeUnit.SECONDS).join(); }

    public synchronized void fail(Throwable error) {
        if (failure == null) failure = error;
        requestStop();
    }

    public void checkFailure() {
        Throwable error = failure;
        if (error instanceof RuntimeException runtime) throw runtime;
        if (error instanceof Error fatal) throw fatal;
        if (error != null) throw new IllegalStateException("渲染线程失败", error);
    }
}
