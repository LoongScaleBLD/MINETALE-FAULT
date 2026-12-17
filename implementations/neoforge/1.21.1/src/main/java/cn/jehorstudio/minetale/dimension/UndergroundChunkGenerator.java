package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.dimension.DimensionInstance;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.TreeRingRainbowCakeModel;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.BuildAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class UndergroundChunkGenerator extends ChunkGenerator {
    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;
    private final long seed;
    private volatile DimensionInstance dimensionInstance;
    public int permission;
    float bodyYaw;
    Runnable sendJoin;
    private KernelRuntime runtime;

    public UndergroundChunkGenerator(BiomeSource biomeSource, long seed){
        super(biomeSource);
        this.seed = DimensionInstance.SEED;
    }

    public static final MapCodec<UndergroundChunkGenerator> CODEC =
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    BiomeSource.CODEC.fieldOf("biome_source")
                            .forGetter(UndergroundChunkGenerator::getBiomeSource),
                    Codec.LONG.fieldOf("seed")
                            .forGetter(generator -> generator.seed)
            ).apply(instance, UndergroundChunkGenerator::new));

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void applyCarvers(WorldGenRegion worldGenRegion, long l, RandomState randomState, BiomeManager biomeManager, StructureManager structureManager, ChunkAccess chunkAccess, GenerationStep.Carving carving) {
        // 洞穴形状由 terrain 步骤决定
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        var pos=chunk.getPos();
        PipelineContext context = dimensionInstance.takeChunkCache(pos.toLong());

        //旧存档如果存在还没有进入Feature阶段的区块，退出后下一次进入存档可能会导致缓存为空。这种情况下需要重算一遍取得缓存。
        if (context==null){
            context=TreeRingRainbowCakeModel.applyShape(pos.x, pos.z,chunk.getMinBuildHeight(),chunk.getHeight(),seed);
            context.releaseBlocks();
        }

        WorldgenBlockAccess access = new WorldgenBlockAccessImplementation(level);

        context.dimensionInstance = dimensionInstance;
        PipelineContext featureContext = context;
        var buildAccess = (BuildAccessImplementation) runtime.bindings().capability(BuildAccess.class);
        // 将宿主生成上下文限定在本次 feature 调用内，异常退出时也会恢复线程上下文。
        runtime.inContext(() -> buildAccess.inChunk(level, pos,
                () -> TreeRingRainbowCakeModel.applyFeature(featureContext, access)));
    }

    @Override
    public void buildSurface(WorldGenRegion worldGenRegion, StructureManager structureManager, RandomState randomState, ChunkAccess chunkAccess) {
        //会使Kernel执行StructurePlan过程、创建结构规划缓存
        int x=chunkAccess.getPos().getMinBlockX();
        int z=chunkAccess.getPos().getMinBlockZ();
        var region = TreeRingRainbowCakeModel.selectRegion(x, z, seed);
        var cache = TreeRingRainbowCakeModel.createRegionStructureCache(x, z, seed, dimensionInstance);
        region.pipeline().structurePlan(cache,x,z,seed);
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion worldGenRegion) {
        // 地形生成阶段不额外放置生物
    }

    @Override
    public int getGenDepth() {
        return HEIGHT;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(
            Blender blender,
            RandomState randomState,
            StructureManager structureManager,
            ChunkAccess chunkAccess) {
        ChunkPos pos = chunkAccess.getPos();
        int minY = chunkAccess.getMinBuildHeight();
        int height = chunkAccess.getMaxBuildHeight() - minY;
        var result = TreeRingRainbowCakeModel.applyShape(pos.x, pos.z, minY, height, seed);

        BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();

        for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
            for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                for (int y = minY; y < minY + height; y++) {
                    var material = result.getBlock(x, y, z);
                    if (material != null) {
                        chunkAccess.setBlockState(
                                blockPos.set(x, y, z),
                                BlockMapping.mapping.get(material),
                                false
                        );
                    }
                }
            }
        }

        dimensionInstance.cacheChunk(pos.toLong(), result);
        return CompletableFuture.completedFuture(chunkAccess);
    }

    @Override
    public int getSeaLevel() {
        return 0;
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types types, LevelHeightAccessor levelHeightAccessor, RandomState randomState) {
        return 0;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor levelHeightAccessor, RandomState randomState) {
        int minY = Math.max(getMinY(), levelHeightAccessor.getMinBuildHeight());
        int maxY = Math.min(getMinY() + getGenDepth(), levelHeightAccessor.getMaxBuildHeight());
        BlockState[] states = new BlockState[Math.max(0, maxY - minY)];
        for (int offset = 0; offset < states.length; offset++) {
            states[offset] = Blocks.AIR.defaultBlockState();
        }
        return new NoiseColumn(minY, states);
    }

    @Override
    public void addDebugScreenInfo(List<String> list, RandomState randomState, BlockPos blockPos) {
    }

    public static void registerEvents(Supplier<KernelRuntime> runtimeSupplier) {
        NeoForge.EVENT_BUS.addListener((LevelEvent.Load event) -> {
            if (!(event.getLevel() instanceof ServerLevel level)) return;

            if (!(level.getChunkSource().getGenerator()
                    instanceof UndergroundChunkGenerator generator)) return;

            KernelRuntime runtime = runtimeSupplier.get();
            if (runtime == null || !runtime.integrated()) return;

            generator.runtime = runtime;
            generator.dimensionInstance = runtime.dimensionInstance();
        });
    }
}
