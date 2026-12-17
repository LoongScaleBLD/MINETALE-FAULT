package cn.jehorstudio.minetale.sync;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.sync.DataKey;
import cn.jehorstudio.minetale.kernel.sync.CrossSideEvents;
import cn.jehorstudio.minetale.kernel.sync.SendKey;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.client.SendToServer;
import cn.jehorstudio.minetale.kernel.sync.server.SendToClient;
import cn.jehorstudio.minetale.kernel.sync.RequestRegistry;
import cn.jehorstudio.minetale.kernel.sync.client.RequestServer;
import cn.jehorstudio.minetale.kernel.sync.server.RequestClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.cbor.CBORFactory;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import cn.jehorstudio.minetale.kernel.dimension.DimensionAccess;
import java.util.Objects;

/** 一个逻辑端的请求状态；调用与收包由该端游戏线程执行。 */
final class SyncChannel implements RequestServer, RequestClient, SendToServer, SendToClient {
    private final ObjectMapper mapper = new ObjectMapper(new CBORFactory());
    // Future 的超时完成可能来自 JDK 定时线程。
    private final ConcurrentHashMap<PendingId, Consumer<byte[]>> pending = new ConcurrentHashMap<>();
    private final BiConsumer<UUID, CustomPacketPayload> send;
    private KernelRuntime runtime;
    private long nextId;

    SyncChannel(BiConsumer<UUID, CustomPacketPayload> send) { this.send = send; }

    void bind(KernelRuntime runtime) { this.runtime = runtime; }

    void unbind() {
        runtime = null;
        pending.clear();
    }

    @Override
    public <E> void send(SendKey<E> key, E event) {
        send(null, key, event);
    }

    @Override
    public <E> void send(UUID player, SendKey<E> key, E event) {
        if (runtime == null) throw new IllegalStateException("同步通道未绑定运行时");
        RuntimeSide receiver = runtime.getSide() == RuntimeSide.CLIENT ? RuntimeSide.SERVER : RuntimeSide.CLIENT;
        if (!CrossSideEvents.keyFor(event, receiver).equals(key)) {
            throw new IllegalArgumentException("跨端事件与 SendKey 不匹配：" + key);
        }
        if (receiver == RuntimeSide.CLIENT) Objects.requireNonNull(player);
        sendEvent(player, key, event, send);
    }

    <E> void sendEvent(UUID player, SendKey<E> key, E event, BiConsumer<UUID, CustomPacketPayload> transport) {
        try {
            transport.accept(player, new SendPayload(SendPayload.typeFor(key.id()), mapper.writeValueAsBytes(event)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void leaveProfile(UUID playerID) {
        runtime.inContext(() -> runtime.bindings().capability(DimensionAccess.class).leaveProfile(playerID));
    }

    void post(Object event) { runtime.post(event); }

    void receive(CrossSideEvents.Entry<?> entry, SendPayload payload) {
        if (runtime == null) return;
        if (!runtime.getSide().accepts(entry.receivers())) {
            throw new IllegalArgumentException("跨端事件不能在当前端接收：" + entry.id());
        }
        try {
            runtime.post(mapper.readValue(payload.data(), entry.type()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public <Q, R> CompletableFuture<R> request(DataKey<Q, R> key, Q query) {
        return request(null, key, query);
    }

    @Override
    public <Q, R> CompletableFuture<R> request(UUID player, DataKey<Q, R> key, Q query) {
        var future = new CompletableFuture<R>();
        var id = new PendingId(player, nextId++);
        pending.put(id, bytes -> {
            try {
                future.complete(mapper.readValue(bytes, key.resultType()));
            } catch (IOException e) {
                future.completeExceptionally(e);
            }
        });
        future.whenComplete((result, error) -> pending.remove(id));
        try {
            send.accept(player, new RequestPayload(id.number(), key.id(), mapper.writeValueAsBytes(query)));
        } catch (IOException | RuntimeException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    void receive(RequestPayload payload, Consumer<CustomPacketPayload> reply) {
        if (runtime == null) return;
        runtime.inContext(() -> {
            var entry = runtime.requests().get(payload.dataId());
            if (entry == null) return;
            try {
                reply.accept(new ResponsePayload(payload.requestId(), evaluate(entry, payload.query())));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private <Q, R> byte[] evaluate(RequestRegistry.Entry<Q, R> entry, byte[] query) throws IOException {
        Q decoded = mapper.readValue(query, entry.key().queryType());
        return mapper.writeValueAsBytes(entry.get(decoded));
    }

    void receive(UUID sender, ResponsePayload payload) {
        if (runtime == null) return;
        var receiver = pending.remove(new PendingId(sender, payload.requestId()));
        if (receiver != null) runtime.inContext(() -> receiver.accept(payload.result()));
    }

    private record PendingId(UUID player, long number) {}
}
