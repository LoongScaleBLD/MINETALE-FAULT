package cn.jehorstudio.minetale.kernel;

import cn.jehorstudio.minetale.kernel.actor.player.Player;
import cn.jehorstudio.minetale.kernel.actor.player.PlayerMap;
import cn.jehorstudio.minetale.kernel.dimension.DimensionInstance;
import cn.jehorstudio.minetale.kernel.dimension.DimensionManager;
import cn.jehorstudio.minetale.kernel.event.EventSystem;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerJoinEvent;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerLeaveEvent;
import cn.jehorstudio.minetale.kernel.runtime.ImplementationBindings;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeState;
import cn.jehorstudio.minetale.kernel.timeline.Timeline;
import cn.jehorstudio.minetale.kernel.sync.RequestRegistry;
import org.greenrobot.eventbus.Subscribe;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Kernel的运行实例
 * Implementation在创建时需要填写所处逻辑端，并处理自己实际的物理端
 * */
public final class KernelRuntime {
    //记录当前线程正在执行的 KernelRuntime
    private static final ThreadLocal<KernelRuntime> CURRENT = new ThreadLocal<>();

    private final Executor executor;

    public void execute(Runnable task){
        executor.execute(()->inContext(task));
    }

    public static KernelRuntime current(){
        KernelRuntime runtime=CURRENT.get();
        if (runtime==null){
            throw new IllegalStateException("还没进入 KernelRuntime 执行上下文");
        }
        return runtime;
    }

    //用这个runtime的上下文执行代码
    public void inContext(Runnable action){
        Objects.requireNonNull(action);

        KernelRuntime previous= CURRENT.get();
        CURRENT.set(this);

        try {
            action.run();
        } finally {
            if (previous==null){
                CURRENT.remove();
            }else {
                CURRENT.set(previous);
            }
        }
    }

    private final RuntimeSide side;
    public RuntimeSide getSide() {return side;}

    public boolean integrated(){
        if (side!=RuntimeSide.CLIENT){
            return side == RuntimeSide.INTEGRATED;
        }else {
            throw new IllegalArgumentException("客户端没有\"集成\"这个概念");
        }
    }

    private RuntimeState state = RuntimeState.CREATING;
    public RuntimeState getState() {return state;}

    private final ImplementationBindings bindings;
    private final EventSystem events;
    private final Timeline timeline;
    private final PlayerMap playerMap;
    private final RequestRegistry requests = new RequestRegistry();
    private final KernelClient client;

    private final DimensionManager dimensionManager;
    public DimensionManager dimensionManager(){return dimensionManager;}

    public EventSystem events() {return events;}

    public ImplementationBindings bindings() {return bindings;}

    public Timeline timeline(){return timeline;}

    public PlayerMap playerMap(){
        if (side==RuntimeSide.CLIENT){
            throw new IllegalArgumentException("PlayerMap 仅存在于Server");
        }else {
            return playerMap;
        }
    }


    public RequestRegistry requests(){return requests;}

    public KernelRuntime(RuntimeSide side,
                         ImplementationBindings bindings,
                         int stepsPerSecond,
                         boolean integrated,
                         Executor executor
                         ){
        this.executor=executor;
        this.side=side == RuntimeSide.SERVER && integrated ? RuntimeSide.INTEGRATED : Objects.requireNonNull(side);
        this.dimensionInstance = this.side == RuntimeSide.INTEGRATED ? new DimensionInstance() : null;
        this.bindings=Objects.requireNonNull(bindings);
        this.events=new EventSystem(this, bindings);
        this.timeline=new Timeline(stepsPerSecond, side, events);


        //Client Only
        this.client=(side==RuntimeSide.CLIENT)? new KernelClient():null;

        //Server Only
        this.playerMap=(side!=RuntimeSide.CLIENT)? new PlayerMap():null;
        this.dimensionManager=new DimensionManager();
    }

    public void post(Object event) {
        events.post(event);
    }

    public void start(){
        if (state!=RuntimeState.CREATING){
            throw new IllegalStateException("不能启动Runtime："+state);
        }

        bindings.validate(side);

        inContext(()->{
            state=RuntimeState.RUNNING;

            if (side!=RuntimeSide.CLIENT){
                this.events.registerSubscriber(this);
                timeline.addActor(dimensionManager);
            }else {
                timeline.addActor(client);
            }
            timeline.startActorTree();

            LogMineTale.LOGGER.info("Runtime已启动: "+side);
        });
    }

    public void stop(){
        if (state==RuntimeState.ENDING) return;

        inContext(()->{
            state=RuntimeState.ENDING;

            timeline.stopActorTree();
            events.stop();

            LogMineTale.LOGGER.info("Runtime已停止: "+side);
        });
    }

    public void advanceStep(){
        inContext(()->{
            post(timeline.advanceStep());
        });
    }

    @Subscribe
    public void whenServerPlayerJoins(PlayerJoinEvent event){
        UUID playerID = event.playerID();
        if (playerMap.getFromUUID(playerID)!=null) return;

        Player player = new Player(playerID);
        timeline.addActor(player);
        playerMap.joinPlayer(playerID, player);
    }

    @Subscribe
    public void whenServerPlayerLeaves(PlayerLeaveEvent event){
        Player player = playerMap.getFromUUID(event.playerID());
        if (player==null) return;

        timeline.removeActor(player);
        playerMap.removePlayer(event.playerID());
    }

    private final DimensionInstance dimensionInstance;
    public DimensionInstance dimensionInstance(){return dimensionInstance;}

}
