package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.kernel.dimension.DimensionInstance;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import cn.jehorstudio.minetale.mixin.dimension.ProfileClientAccess;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import cn.jehorstudio.minetale.MineTale;
import java.nio.file.LinkOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.NbtUtils;

public final class ProfileWorld {
    private enum Phase { OPEN, PLAY, CLOSE }
    private static ProfileWorld active;
    private static final String TEMPORARY_MARKER = ".minetale-profile";
    private static boolean checkedSaves;

    private final List<Runnable> pendingEvents = new ArrayList<>();

    public static void onServer(Connection connection, Runnable event) {
        var world = active;
        if (world == null || world.remote != connection || world.phase == Phase.CLOSE) return;
        if (world.phase == Phase.OPEN) world.pendingEvents.add(event);
        else {
            var server = Minecraft.getInstance().getSingleplayerServer();
            if (server != null) server.execute(event);
        }
    }

    private final Runnable sendJoin;
    private final Connection remote;
    private final IntegratedServer lanServer;
    private static volatile IntegratedServer backgroundLan;
    public static IntegratedServer backgroundLan() { return backgroundLan; }
    private final String origin;
    private DimensionAccessImplementation.Snapshot snapshot;
    private Phase phase = Phase.OPEN;
    private String temporary;

    private ProfileWorld(Runnable sendJoin, Connection remote) {
        this.sendJoin = sendJoin;
        this.remote = remote;
        this.lanServer = remote != null && remote.isMemoryConnection() ? Minecraft.getInstance().getSingleplayerServer() : null;
        this.origin = remote == null ? Minecraft.getInstance().getSingleplayerServer()
                .getWorldPath(LevelResource.ROOT).normalize().getFileName().toString() : null;
    }

    static void openLocal(Runnable sendJoin, DimensionAccessImplementation.Snapshot snapshot) {
        Minecraft.getInstance().execute(() -> { open(sendJoin, null); active.snapshot = snapshot; });
    }

    static void leaveLocal() {
        Minecraft.getInstance().execute(ProfileWorld::requestReturn);
    }

    public static void open(Runnable sendJoin, Connection connection) {
        if (active == null) {
            active = new ProfileWorld(sendJoin, connection);
            if (connection != null) active.snapshot = connection.channel().attr(DimensionAccessImplementation.Snapshot.DATA).getAndSet(null);
        }
    }

    static void requestReturn() {
        if (active != null) active.phase = Phase.CLOSE;
    }

    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!checkedSaves) {
            checkedSaves = true;
            var source = mc.getLevelSource();
            try (var saves = Files.newDirectoryStream(source.getBaseDir(), "minetale-*")) {
                for (var save : saves) {
                    if (Files.isRegularFile(save.resolve(TEMPORARY_MARKER), LinkOption.NOFOLLOW_LINKS)
                            && !Files.isSymbolicLink(save)) deleteTemporary(mc, save.getFileName().toString());
                }
            } catch (IOException error) {
                LogUtils.getLogger().warn("无法检查异常退出的地底存档", error);
            }
        }
        if (active == null) return;
        if (active.remote != null && !active.remote.isConnected()) {
            active.finish(mc);
            return;
        }
        switch (active.phase) {
            case OPEN -> active.create(mc);
            case PLAY -> {
                if (mc.getSingleplayerServer() == null) {
                    active.finish(mc);
                }
            }
            case CLOSE -> active.finish(mc);
        }
    }

    private void create(Minecraft mc) {
        if (lanServer != null) {
            backgroundLan = lanServer;
            ((ProfileClientAccess)mc).minetale$server(null);
        }
        if (origin != null) disconnect(mc);
        try {
            temporary = Files.createTempDirectory(mc.getLevelSource().getBaseDir(), "minetale-").getFileName().toString();
            Files.createFile(mc.getLevelSource().getBaseDir().resolve(temporary).resolve(TEMPORARY_MARKER));
            var data = snapshot.data().copy();
            for (var key : List.of("RootVehicle", "Passengers", "Dimension", "SpawnDimension", "SpawnX", "SpawnY", "SpawnZ", "SleepingX", "SleepingY", "SleepingZ")) data.remove(key);
            data.putString("Dimension", DimensionRegistry.UNDERGROUND.location().toString());
            var position = new ListTag();
            position.add(DoubleTag.valueOf(snapshot.position().x));
            position.add(DoubleTag.valueOf(snapshot.position().y));
            position.add(DoubleTag.valueOf(snapshot.position().z));
            data.put("Pos", position);
            var rotation = new ListTag();
            rotation.add(FloatTag.valueOf(snapshot.yaw()));
            rotation.add(FloatTag.valueOf(snapshot.pitch()));
            data.put("Rotation", rotation);
            data.putUUID("UUID", mc.getGameProfile().getId());
            NbtUtils.addCurrentDataVersion(data);
            var directory = Files.createDirectories(mc.getLevelSource().getBaseDir().resolve(temporary).resolve("playerdata"));
            NbtIo.writeCompressed(data, directory.resolve(mc.getGameProfile().getId() + ".dat"));
            var settings = new LevelSettings(temporary, GameType.byId(data.getInt("playerGameType")), false, Difficulty.NORMAL,
                    snapshot.permission() > 0, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(temporary, settings, WorldOptions.defaultWithRandomSeed(),
                    this::dimensions, new TitleScreen());
            if (phase == Phase.OPEN) {
                phase = Phase.PLAY;
                pendingEvents.forEach(mc.getSingleplayerServer()::execute);
                pendingEvents.clear();
            }
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().error("地底世界穿越失败", error);
            phase = Phase.CLOSE;
        }
    }

    private void finish(Minecraft mc) {
        close(mc);
        if (lanServer != null) {
            backgroundLan = null;
            if (remote.isConnected()) {
                var client = (ProfileClientAccess)mc;
                client.minetale$server(lanServer);
                client.minetale$local(true);
            } else lanServer.halt(true);
        }
        if (origin != null) {
            mc.createWorldOpenFlows().openWorld(origin, () -> mc.setScreen(new TitleScreen()));
        } else if (remote.isConnected()) {
            remote.send(new ServerboundCustomPayloadPacket(new DimensionAccessImplementation.Return()));
        } else {
            remote.handleDisconnection();
        }
    }

    private WorldDimensions dimensions(RegistryAccess access) {
        var stems = new HashMap<>(WorldPresets.createNormalWorldDimensions(access).dimensions());
        var id = DimensionRegistry.UNDERGROUND.location();
        var type = access.registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, id));
        var biome = access.registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS);
        var generator = new UndergroundChunkGenerator(new FixedBiomeSource(biome), DimensionInstance.SEED);
        generator.bodyYaw = snapshot.bodyYaw();
        generator.permission = snapshot.permission();
        generator.sendJoin = sendJoin;
        stems.put(ResourceKey.create(Registries.LEVEL_STEM, id), new LevelStem(type, generator));
        return new WorldDimensions(stems);
    }

    public static void onPauseMenuInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof PauseScreen) || !temporaryWorld()) return;
        var shareToLan = Component.translatable("menu.shareToLan");
        for (var widget : event.getListenersList()) {
            if (widget instanceof Button button && shareToLan.equals(button.getMessage())) button.active = false;
        }
    }

    public static boolean temporaryWorld() {
        return active != null && active.temporary != null;
    }

    public static boolean leaveFromMenu() {
        if (!temporaryWorld()) return false;
        leaveThroughKernel();
        return true;
    }

    private static void leaveThroughKernel() {
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server != null && server.getLevel(DimensionRegistry.UNDERGROUND) != null && active.phase == Phase.PLAY) {
            server.submit(() -> MineTale.SYNC.leaveProfile(server.getSingleplayerProfile().getId())).join();
        } else requestReturn();
    }

    public static void shutDown(GameShuttingDownEvent event) {
        var world = active;
        if (world == null) return;
        leaveThroughKernel();
        world.close(Minecraft.getInstance());
        if (world.remote != null) world.remote.disconnect(Component.translatable("disconnect.quitting"));
        if (world.lanServer != null) {
            world.lanServer.halt(true);
            backgroundLan = null;
        }
    }

    private void close(Minecraft mc) {
        active = null;
        if (temporary == null) return;
        var server = mc.getSingleplayerServer();
        if (server != null) {
            // 本地玩家还未登录时，没有玩家断线事件负责停止集成服务端。
            if (mc.level == null) server.halt(true);
            disconnect(mc);
        }
        deleteTemporary(mc, temporary);
    }

    private static void deleteTemporary(Minecraft mc, String temporary) {
        try (var storage = mc.getLevelSource().createAccess(temporary)) {
            storage.deleteLevel();
        } catch (IOException error) {
            LogUtils.getLogger().error("世界线缓存 {} 清理失败", temporary, error);
        }
    }

    private static void disconnect(Minecraft mc) {
        if (mc.level != null) mc.level.disconnect();
        mc.disconnect();
    }
}
