package cn.jehorstudio.minetale.kernel.engine;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.LogMineTale;
import cn.jehorstudio.minetale.kernel.engine.actor.Scene;
import cn.jehorstudio.minetale.kernel.engine.actor.collision.CollisionRouter;
import cn.jehorstudio.minetale.kernel.engine.play.CompiledPlay;
import cn.jehorstudio.minetale.kernel.engine.play.Play;
import cn.jehorstudio.minetale.kernel.engine.play.TextureAtlas;
import cn.jehorstudio.minetale.kernel.engine.render.*;
import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import cn.jehorstudio.minetale.kernel.engine.render.event.WindowSizeChanged;
import cn.jehorstudio.minetale.kernel.engine.render.capability.RenderContextAccess;
import cn.jehorstudio.minetale.kernel.engine.render.capability.RenderDisplayAccess;
import cn.jehorstudio.minetale.kernel.capability.Access;
import cn.jehorstudio.minetale.kernel.event.EventSystem;
import cn.jehorstudio.minetale.kernel.engine.render.data.RenderSnapshot;
import cn.jehorstudio.minetale.kernel.engine.render.data.SnapshotQueue;
import cn.jehorstudio.minetale.kernel.lib.key.KeyPressEvent;
import cn.jehorstudio.minetale.kernel.lib.key.KeyReleaseEvent;
import cn.jehorstudio.minetale.kernel.timeline.RenderClock;
import org.greenrobot.eventbus.Subscribe;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

public final class EngineRuntime{

    private static final int TPS = 30;

    private static final long STEP_NS = 1_000_000_000L/TPS;

    private final EngineTimeline timeline=new EngineTimeline(TPS);
    private final RenderClock renderClock=timeline.renderClock();

    private final Scene scene;

    public CollisionRouter collisions() {
        return scene.collisions();
    }

    private final TextureAtlas atlas;

    public EngineRuntime(){
        this(new Scene(new Vector3d(), new Quaterniond()));
    }
    public EngineRuntime(Scene scene) {
        this.scene = scene;
        this.atlas = scene.atlas();
    }

    private final KernelRuntime runtime=KernelRuntime.current();
    private final EventSystem events=runtime.events();

    private final RenderDisplayAccess display = Access.get(RenderDisplayAccess.class);
    private volatile boolean running;
    private Thread clockThread;
    private final AtomicBoolean stepPending = new AtomicBoolean();
    private SnapshotQueue snapshots;
    private RenderWorker renderer;
    private DisplaySession session;
    private boolean subscribed;

    public boolean running() { return running && session != null && !session.stopping(); }

    /** 设备选择、首代图像导入和展示在宿主渲染线程上同步完成 */
    public void start() throws GpuCompatibilityException {
        if (clockThread != null) return;
        var target = display.target();
        var context = Access.get(RenderContextAccess.class);
        var initial = new Extent(context.width_window(), context.height_window());
        snapshots = new SnapshotQueue();
        stepPending.set(false);
        renderer = new RenderWorker(snapshots, renderClock);
        clockThread = new Thread(() -> runWorker(this::clockLoop), "MINETALE-DT-Clock");
        try {
            session = renderer.start(new PlayAssets(atlas), target, RenderOptions.defaults(), initial);
            session.pollGeneration().ifPresent(next -> {
                try {
                    display.importGeneration(next);
                    session.acknowledgeImport(next.generation(), DisplaySession.ImportResult.SUCCESS);
                } catch (Throwable error) {
                    session.acknowledgeImport(next.generation(), new DisplaySession.ImportResult(error));
                    session.acknowledgeDetach(next.generation());
                    throw error;
                }
            });
            display.show(session);
            events.registerSubscriber(this);
            subscribed = true;
            timeline.addActor(scene);
            scene.onStart();
            running = true;
            renderer.requestFrame();
            clockThread.start();
        } catch (Throwable error) {
            try {
                finish();
            } catch (Throwable cleanup) {
                if (cleanup != error) error.addSuppressed(cleanup);
            }
            throw error;
        }
    }

    @Subscribe
    public void onWindowSize(WindowSizeChanged event) {
        if (running) renderer.resize(new Extent(event.width(), event.height()));
    }

    private void runWorker(Runnable loop){
        try {
            loop.run();
        } catch (Throwable error){
            error.printStackTrace();
            LogMineTale.LOGGER.error(
                    Thread.currentThread().getName()+" 运行失败",
                    error
            );
        }
    }

    private void requestStop(){
        running=false;
        LockSupport.unpark(clockThread);
        renderer.requestStop();
    }

    private void clockLoop(){
        try{
            long deadline=System.nanoTime();
            while (running){
                deadline+=STEP_NS;

                requestStep();

                long now=System.nanoTime();
                if (now-deadline>=0) deadline=now;

                long remaining;
                while (running &&
                        (remaining=deadline-System.nanoTime())>0){
                    LockSupport.parkNanos(remaining);
                }
            }
        }finally {
            requestStop();
        }
    }

    private void requestStep(){
        if (!stepPending.compareAndSet(false, true)) return;

        SnapshotQueue target=snapshots;

        try{
            runtime.execute(()->{
                if (snapshots!=target) return;

                try{
                    if (!running) return;

                    timeline.advanceStep();

                    target.publish(
                            RenderSnapshot.capture(scene, timeline.getStep())
                    );
                    session.wake();
                } catch (Throwable error){
                    error.printStackTrace();

                    LogMineTale.LOGGER.error(
                            "DT引擎: 逻辑执行失败", error
                    );

                    requestStop();
                } finally {
                    stepPending.set(false);
                }
            });
        } catch (RuntimeException | Error error){
            stepPending.set(false);
            throw error;
        }
    }

    public void finish() {
        if (clockThread == null) return;
        requestStop();
        boolean interrupted = false;
        while (clockThread.isAlive()) {
            try {
                clockThread.join();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        try {
            if (session != null) {
                // 先让宿主排空归还与拆除，再等待设备销毁。
                display.hide(session);
                renderer.stopped().toCompletableFuture().join();
                session.checkFailure();
            }
        } finally {
            scene.remove();
            if (subscribed) events.unregisterSubscriber(this);
            clockThread = null;
            renderer = null;
            session = null;
            snapshots = null;
            subscribed = false;
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    public static EngineRuntime load(Path path) throws IOException{
        try(var play= Play.load(path)) {
            var compiled= CompiledPlay.compile(play);
            var scene=compiled.createScene(new Vector3d(),new Quaterniond());

            return new EngineRuntime(scene);
        }
    }

    @Subscribe
    public void onKeyPressed(KeyPressEvent event){
        if (running){
            scene.keyPressed(event.key());
        }
    }

    @Subscribe
    public void onKeyReleased(KeyReleaseEvent event){
        if (running){
            scene.keyReleased(event.key());
        }
    }
}
