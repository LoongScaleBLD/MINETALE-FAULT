package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.BuildAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.BuildingBox;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.BuildingTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/** 每个服务端运行实例独立缓存模板，生成区块上下文按线程隔离。 */
public final class BuildAccessImplementation implements BuildAccess {
    private final ConcurrentHashMap<String, StructureTemplate> templates = new ConcurrentHashMap<>();
    private final ThreadLocal<ChunkContext> current = new ThreadLocal<>();

    public void inChunk(WorldGenLevel level, ChunkPos chunk, Runnable action) {
        Objects.requireNonNull(level);
        Objects.requireNonNull(chunk);
        Objects.requireNonNull(action);
        ChunkContext previous = current.get();
        current.set(new ChunkContext(level, chunk));
        try {
            action.run();
        } finally {
            if (previous == null) current.remove();
            else current.set(previous);
        }
    }

    @Override
    public void build(BuildingBox box) {
        Objects.requireNonNull(box);
        ChunkContext context = current.get();
        if (context == null) throw new IllegalStateException("建筑放置必须在区块 feature 生成上下文中调用");
        WorldGenLevel level = context.level();
        ChunkPos chunk = context.chunk();
        int minX = Math.max(box.x(), chunk.getMinBlockX());
        int minZ = Math.max(box.z(), chunk.getMinBlockZ());
        int maxX = Math.min(box.x() + box.width() - 1, chunk.getMaxBlockX());
        int maxZ = Math.min(box.z() + box.depth() - 1, chunk.getMaxBlockZ());
        if (minX > maxX || minZ > maxZ) return;
        if (box.y() < level.getMinBuildHeight() || (long) box.y() + box.height() > level.getMaxBuildHeight()) {
            throw new IllegalArgumentException("建筑超出世界高度: " + box);
        }

        BuildingTemplate resource = box.resource();
        StructureTemplate template = templates.computeIfAbsent(resource.resource(), path -> load(level, path));
        if (template.getSize().getX() != resource.width() || template.getSize().getY() != resource.height()
                || template.getSize().getZ() != resource.depth()) {
            throw new IllegalStateException("结构实际尺寸与模板元数据不一致: " + resource.resource());
        }
        Rotation rotation = switch (box.rotation()) {
            case NONE -> Rotation.NONE;
            case CLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            case CLOCKWISE_180 -> Rotation.CLOCKWISE_180;
            case COUNTERCLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
        };
        BlockPos minimum = new BlockPos(box.x(), box.y(), box.z());
        BlockPos origin = template.getZeroPositionWithTransform(minimum, Mirror.NONE, rotation);
        long seed = level.getSeed() ^ minimum.asLong() ^ ((long) resource.resource().hashCode() << 32) ^ rotation.ordinal();
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .setBoundingBox(new BoundingBox(minX, box.y(), minZ, maxX, box.y() + box.height() - 1, maxZ))
                .setRandom(RandomSource.create(seed))
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
                .setKnownShape(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)
                .setIgnoreEntities(false);
        if (!template.placeInWorld(level, origin, origin, settings, RandomSource.create(seed ^ chunk.toLong()),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            throw new IllegalStateException("建筑结构无法放置（结构为空或无有效调色板）: " + resource.resource());
        }
    }

    private static StructureTemplate load(WorldGenLevel level, String path) {
        try (var source = BuildingTemplate.class.getResourceAsStream("/" + path)) {
            if (source == null) throw new IOException("Classpath 资源不存在");
            BufferedInputStream buffered = new BufferedInputStream(source);
            buffered.mark(2);
            boolean gzip = buffered.read() == 0x1f && buffered.read() == 0x8b;
            buffered.reset();
            try (DataInputStream input = new DataInputStream(gzip ? new GZIPInputStream(buffered) : buffered)) {
                // 使用宿主的数据版本迁移和方块注册表解析完整结构。
                return level.getLevel().getStructureManager().readStructure(NbtIo.read(input, NbtAccounter.unlimitedHeap()));
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("建筑结构加载失败: " + path, e);
        }
    }

    private record ChunkContext(WorldGenLevel level, ChunkPos chunk) {}
}
