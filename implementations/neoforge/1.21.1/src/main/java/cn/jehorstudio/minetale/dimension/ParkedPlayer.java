package cn.jehorstudio.minetale.dimension;

import io.netty.util.AttributeKey;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.mixin.dimension.ProfileAdvancementsAccess;
import cn.jehorstudio.minetale.mixin.dimension.ProfilePlayerListAccess;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

public final class ParkedPlayer {
    private static final AttributeKey<ParkedPlayer> KEY = AttributeKey.valueOf("minetale:parked_player");
    private final ServerPlayer player;
    private final ServerLevel origin;
    private final Vec3 position;
    private final float yaw, pitch;
    private final boolean noGravity;
    private final Vec3 motion;
    private final Connection connection;
    private final DimensionAccessImplementation.Snapshot snapshot;
    private final Runnable join;
    private boolean moving;
    private boolean returning;
    public boolean moving() { return moving; }
    public boolean holdingPackets() { return !returning; }

    public static ParkedPlayer get(Connection connection) { return connection.channel().attr(KEY).get(); }

    public ParkedPlayer(ServerPlayer player, DimensionAccessImplementation.Snapshot snapshot, Runnable join) {
        this.player = player;
        this.snapshot = snapshot;
        this.join = join;
        origin = player.serverLevel();
        position = player.position();
        motion = player.getDeltaMovement();
        yaw = player.getYRot();
        pitch = player.getXRot();
        noGravity = player.isNoGravity();
        connection = player.connection.getConnection();
    }

    public void park() {
        connection.channel().attr(KEY).set(this);
        moving = true;
        player.teleportTo(player.server.getLevel(DimensionRegistry.UNDERGROUND), 0.5, 80, 0.5, yaw, pitch);
        moving = false;
        if (player.serverLevel() == origin) {
            connection.channel().attr(KEY).set(null);
            return;
        }
        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.switchToConfig();
    }

    public void saveOrigin(CompoundTag data) {
        for (var key : List.of("Pos", "Rotation", "Motion", "Dimension", "NoGravity")) {
            var value = snapshot.data().get(key);
            if (value == null) data.remove(key);
            else data.put(key, value.copy());
        }
    }

    public void configured() {
        player.server.execute(() -> {
            connection.send(new ClientboundCustomPayloadPacket(snapshot));
            join.run();
        });
    }

    private void restore() {
        moving = true;
        player.teleportTo(origin, position.x, position.y, position.z, yaw, pitch);
        player.setNoGravity(noGravity);
        player.setDeltaMovement(motion);
        connection.channel().attr(KEY).set(null);
    }

    public void disconnected(DisconnectionDetails details) {
        abandon();
        player.connection.onDisconnect(details);
    }

    public void abandon() {
        MineTale.SYNC.leaveProfile(player.getUUID());
        restore();
    }

    public void resume() {
        var cookie = new CommonListenerCookie(player.getGameProfile(), player.connection.latency(), player.clientInformation(), false, player.connection.getConnectionType());
        var server = player.server;
        var list = server.getPlayerList();
        var listener = new ServerGamePacketListenerImpl(server, connection, player, cookie);
        connection.setupInboundProtocol(GameProtocols.SERVERBOUND_TEMPLATE.bind(
                RegistryFriendlyByteBuf.decorator(server.registryAccess(), cookie.connectionType())), listener);
        var rules = origin.getGameRules();
        connection.send(new ClientboundLoginPacket(player.getId(), origin.getLevelData().isHardcore(), server.levelKeys(),
                list.getMaxPlayers(), list.getViewDistance(), list.getSimulationDistance(),
                rules.getBoolean(GameRules.RULE_REDUCEDDEBUGINFO), !rules.getBoolean(GameRules.RULE_DO_IMMEDIATE_RESPAWN),
                rules.getBoolean(GameRules.RULE_LIMITED_CRAFTING), player.createCommonSpawnInfo(origin), server.enforceSecureProfile()));
        returning = true;
        listener.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(list.getPlayers()));
        restore();
        for (var boss : server.getCustomBossEvents().getEvents()) {
            if (boss.isVisible() && boss.getPlayers().contains(player)) listener.send(ClientboundBossEventPacket.createAddPacket(boss));
        }
        listener.send(new ClientboundUpdateRecipesPacket(server.getRecipeManager().getOrderedRecipes()));
        player.getRecipeBook().sendInitialRecipeBook(player);
        ((ProfilePlayerListAccess)list).minetale$sendScoreboard(origin.getScoreboard(), player);
        var advancements = player.getAdvancements();
        var visible = ((ProfileAdvancementsAccess)advancements).minetale$visible();
        var progress = new HashMap<ResourceLocation, AdvancementProgress>();
        for (var holder : visible) progress.put(holder.id(), advancements.getOrStartProgress(holder));
        listener.send(new ClientboundUpdateAdvancementsPacket(true, visible, Set.of(), progress));
        player.getStats().markAllDirty();
        NeoForge.EVENT_BUS.post(new OnDatapackSyncEvent(list, player));
    }
}
