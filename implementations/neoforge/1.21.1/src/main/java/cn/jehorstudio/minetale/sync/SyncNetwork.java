package cn.jehorstudio.minetale.sync;

import cn.jehorstudio.minetale.kernel.dimension.event.PlayerJoinUnderground;
import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.sync.CrossSideEvents;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
import cn.jehorstudio.minetale.kernel.sync.client.SendToServer;
import cn.jehorstudio.minetale.kernel.sync.server.SendToClient;
import cn.jehorstudio.minetale.kernel.sync.client.RequestServer;
import cn.jehorstudio.minetale.kernel.sync.server.RequestClient;
import cn.jehorstudio.minetale.kernel.sync.SendToIntegrated;
import cn.jehorstudio.minetale.dimension.DimensionAccessImplementation;
import cn.jehorstudio.minetale.dimension.ProfileWorld;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import java.util.UUID;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Client Runtime 的持有者通过 bindClient/unbindClient 接入连接生命周期。 */
public final class SyncNetwork implements SendToIntegrated {
    @Override
    public <E> void send(UUID playerID, E event) {
        var key = CrossSideEvents.keyFor(event, RuntimeSide.INTEGRATED);
        var server = servers.get();
        var connection = new DimensionAccessImplementation(server).heldConnection(playerID);
        if (connection != null) {
            serverChannels.get().sendEvent(playerID, key, event, (player, packet) ->
                    connection.send(new ClientboundCustomPayloadPacket(packet)));
        } else if (!server.isDedicatedServer()) {
            serverChannels.get().post(event);
        }
    }

    public <E> void sendFromClient(UUID playerID, E event) {
        CrossSideEvents.keyFor(event, RuntimeSide.INTEGRATED);
        var integrated = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        if (integrated != null) integrated.execute(() -> serverChannels.get().post(event));
    }

    private final ThreadLocal<MinecraftServer> servers = new ThreadLocal<>();
    private final SyncChannel clientChannel = new SyncChannel(
            (player, payload) -> PacketDistributor.sendToServer(payload));
    private final ThreadLocal<SyncChannel> serverChannels = new ThreadLocal<>();

    public RequestServer requestServer() { return clientChannel; }
    public RequestClient requestClient() { return serverChannels.get(); }
    public SendToServer sendToServer() { return clientChannel; }
    public SendToClient sendToClient() { return serverChannels.get(); }

    public void bindClient(KernelRuntime runtime) { clientChannel.bind(runtime); }
    public void unbindClient() { clientChannel.unbind(); }

    public void openServer(MinecraftServer server) {
        servers.set(server);
        serverChannels.set(new SyncChannel((player, payload) ->
                PacketDistributor.sendToPlayer(server.getPlayerList().getPlayer(player), payload)));
    }

    public void bindServer(KernelRuntime runtime) {
        serverChannels.get().bind(runtime);
    }

    public void leaveProfile(UUID playerID) { serverChannels.get().leaveProfile(playerID); }

    public void unbindServer() {
        serverChannels.get().unbind();
        serverChannels.remove();
        servers.remove();
    }

    public void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        for (var entry : CrossSideEvents.all()) {
            var type = SendPayload.typeFor(entry.id());
            var codec = SendPayload.codec(type);
            if (RuntimeSide.INTEGRATED.accepts(entry.receivers())) {
                registrar.configurationToClient(type, codec, (payload, context) -> {
                    Runnable post = () -> serverChannels.get().receive(entry, payload);
                    if (entry.type().equals(PlayerJoinUnderground.class)) {
                        ProfileWorld.open(post, context.connection());
                    } else {
                        ProfileWorld.onServer(context.connection(), post);
                    }
                });
            }
            if (entry.receivers().contains(RuntimeSide.SERVER) && entry.receivers().contains(RuntimeSide.CLIENT)) {
                registrar.playBidirectional(type, codec, (payload, context) -> {
                    var channel = context.flow() == PacketFlow.SERVERBOUND ? serverChannels.get() : clientChannel;
                    channel.receive(entry, payload);
                });
            } else if (entry.receivers().contains(RuntimeSide.SERVER)) {
                registrar.playToServer(type, codec, (payload, context) -> serverChannels.get().receive(entry, payload));
            } else if (entry.receivers().contains(RuntimeSide.CLIENT)) {
                registrar.playToClient(type, codec, (payload, context) -> clientChannel.receive(entry, payload));
            }
        }
        registrar.playBidirectional(RequestPayload.TYPE, RequestPayload.CODEC, (payload, context) -> {
            var channel = context.flow() == PacketFlow.SERVERBOUND ? serverChannels.get() : clientChannel;
            channel.receive(payload, context::reply);
        });
        registrar.playBidirectional(ResponsePayload.TYPE, ResponsePayload.CODEC, (payload, context) -> {
            if (context.flow() == PacketFlow.SERVERBOUND) {
                serverChannels.get().receive(context.player().getUUID(), payload);
            } else {
                clientChannel.receive(null, payload);
            }
        });
    }
}
