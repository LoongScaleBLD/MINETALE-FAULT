package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.kernel.dimension.DimensionAccess;
import cn.jehorstudio.minetale.kernel.dimension.transition.InitialState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import io.netty.util.AttributeKey;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

public record DimensionAccessImplementation(MinecraftServer server) implements DimensionAccess {
    public record Snapshot(CompoundTag data, int permission, Vec3 position, float yaw, float pitch, float bodyYaw) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("minetale", "profile_player"));
        static final AttributeKey<Snapshot> DATA = AttributeKey.valueOf("minetale:profile_player");
        static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC = StreamCodec.of(
                (buf, state) -> {
                    buf.writeNbt(state.data);
                    buf.writeByte(state.permission);
                    buf.writeVec3(state.position);
                    buf.writeFloat(state.yaw);
                    buf.writeFloat(state.pitch);
                    buf.writeFloat(state.bodyYaw);
                }, buf -> new Snapshot(buf.readNbt(), buf.readByte(), buf.readVec3(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
        public Type<Snapshot> type() { return TYPE; }
    }

    public record Return() implements CustomPacketPayload {
        static final Type<Return> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("minetale", "return_profile"));
        static final StreamCodec<FriendlyByteBuf, Return> CODEC = StreamCodec.unit(new Return());
        public Type<Return> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.configurationToClient(Snapshot.TYPE, Snapshot.CODEC, (packet, ctx) -> ctx.connection().channel().attr(Snapshot.DATA).set(packet));
        registrar.configurationBidirectional(Return.TYPE, Return.CODEC, (packet, ctx) -> {
            if (ctx.flow() == PacketFlow.CLIENTBOUND) {
                ProfileWorld.requestReturn();
            } else if (ParkedPlayer.get(ctx.connection()) != null) {
                ((ServerConfigurationPacketListenerImpl) ctx.listener()).startConfiguration();
            }
        });
    }

    @Override
    public void enterUnderground(UUID playerID, InitialState initialState, Runnable sendJoin) {
        var player = server.getPlayerList().getPlayer(playerID);
        if (player == null) return;
        var position = initialState.position();
        var right = initialState.viewerRotation().transformPositiveX(new Vector3d());
        var forward = initialState.viewerRotation().transformPositiveZ(new Vector3d());
        var body = initialState.bodyRotation().transformPositiveX(new Vector3d());
        var snapshot = new Snapshot(player.saveWithoutId(new CompoundTag()), server.getProfilePermissions(player.getGameProfile()),
                new Vec3(position.x, position.y, position.z), (float) Math.toDegrees(Math.atan2(right.z, right.x)),
                (float) Math.toDegrees(Math.atan2(-forward.y, Math.hypot(forward.x, forward.z))),
                (float) Math.toDegrees(Math.atan2(body.z, body.x)));
        if (!server.isPublished() && server.isSingleplayerOwner(player.getGameProfile())) {
            ProfileWorld.openLocal(sendJoin, snapshot);
            return;
        }
        new ParkedPlayer(player, snapshot, sendJoin).park();
    }

    @Override
    public void leaveUnderground(UUID playerID) {
        var player = server.getPlayerList().getPlayer(playerID);
        if (player != null && !server.isPublished() && server.isSingleplayerOwner(player.getGameProfile())) {
            ProfileWorld.leaveLocal();
        } else {
            var connection = heldConnection(playerID);
            if (connection != null) connection.send(new ClientboundCustomPayloadPacket(new Return()));
        }
    }

    @Override
    public boolean inUndergroundDimension(UUID playerID) {
        var player = server.getPlayerList().getPlayer(playerID);
        return player != null && player.serverLevel().dimension().equals(DimensionRegistry.UNDERGROUND);
    }

    public Connection heldConnection(UUID playerID) {
        var player = server.getPlayerList().getPlayer(playerID);
        if (player == null) return null;
        var connection = player.connection.getConnection();
        return connection.isConnected() && ParkedPlayer.get(connection) != null ? connection : null;
    }
}
