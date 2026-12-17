package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.BlockMappings;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.Hash3D;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.Value3D;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Feature;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Regions;
import org.joml.Vector3d;

public class SnowdinFeature implements Feature {

    private static final double TREE_DENSITY = .96 * 3 / 64;
    private static final int MIN_TREE_HEIGHT = 7;
    private static final int MAX_TREE_HEIGHT = 12;
    private static final int MAX_CROWN_RADIUS = 3;
    private static final BlockMappings[] BLOCKS = BlockMappings.values();

    @Override
    public void process(PipelineContext context, WorldgenBlockAccess access) {

        Value3D forest = new Value3D(.012f, context.seed + 802, new Vector3d());
        Hash3D treeRandom = new Hash3D(1, context.seed + 803, new Vector3d());
        Value3D snowNoise = new Value3D(.1f, context.seed, new Vector3d());
        for (int x=context.startX;x<context.startX+16;x++){
            for (int z=context.startZ;z<context.startZ+16;z++){
                if (context.getRegion(x,z)!=Regions.SNOWDIN.ordinal()){continue;}

                plantSpruce(context, access, forest, treeRandom, snowNoise, x, z);
            }
        }
    }

    private static void plantSpruce(PipelineContext context, WorldgenBlockAccess access,
                                    Value3D forest, Hash3D random, Value3D snowNoise, int x, int z) {
        if ((context.getMask2D(x, z) & SnowdinTerrain.PLAIN) == 0) return;
        double chance = random.sample(x, 0, z);
        if (chance >= TREE_DENSITY) return;
        int groundY = context.getGroundHeigh(x, z);
        if (groundY == PipelineContext.NO_GROUND_HEIGHT
                || groundY < context.minY || groundY >= context.minY + context.height
                || chance >= TREE_DENSITY * ToolMath.smooth(-.35, .20, forest.sample(x, 0, z))
                || access.read(x, groundY, z) != BlockMappings.SNOW_BLOCK) return;

        int height = 1 + MIN_TREE_HEIGHT + Math.min(MAX_TREE_HEIGHT - MIN_TREE_HEIGHT,
                (int) (random.sample(x, 17, z) * (MAX_TREE_HEIGHT - MIN_TREE_HEIGHT + 1)));
        int crownStart = random.sample(x, 18, z) < .5 ? 3 : 4;
        int maxRadius = random.sample(x, 19, z) < .5 ? MAX_CROWN_RADIUS - 1 : MAX_CROWN_RADIUS;
        int radius = random.sample(x, 20, z) < .5 ? 0 : 1;
        int radiusLimit = 1;
        int resetRadius = 0;
        // 原版 SpruceFoliagePlacer：自顶向下扩展叶片行，达到阈值后收回，再扩大下一层枝冠。
        for (int dy = height; dy >= 1; dy--) {
            int extent = dy >= crownStart ? radius : 0;
            for (int dx = -extent; dx <= extent; dx++) {
                for (int dz = -extent; dz <= extent; dz++) {
                    if (extent > 0 && Math.abs(dx) == extent && Math.abs(dz) == extent) continue;
                    var block = dx == 0 && dz == 0 && dy < height
                            ? BlockMappings.SPRUCE_LOG : BlockMappings.SNOWDIN_SPRUCE_LEAVE;
                    int leafX = x + dx, y = groundY + dy, leafZ = z + dz;
                    if (y >= context.minY + context.height) continue;
                    if (placeTreeBlock(access, block, leafX, y, leafZ)
                            && block == BlockMappings.SNOWDIN_SPRUCE_LEAVE
                            && y + 1 < context.minY + context.height
                            && access.read(leafX, y + 1, leafZ) == BlockMappings.AIR) {
                        int snowLevel = 1 + Math.min(2,
                                (int) Math.floor(Math.abs(snowNoise.sample(leafX, 0, leafZ)) * 3));
                        access.write(BLOCKS[BlockMappings.SNOW_LEVEL_1.ordinal() + snowLevel - 1],
                                leafX, y + 1, leafZ);
                    }
                }
            }
            if (radius >= radiusLimit) {
                radius = resetRadius;
                resetRadius = 1;
                radiusLimit = Math.min(radiusLimit + 1, maxRadius);
            } else {
                radius++;
            }
        }
    }

    private static boolean placeTreeBlock(WorldgenBlockAccess access, BlockMappings block, int x, int y, int z) {
        var previous = access.read(x, y, z);
        // 树叶只填充空气；原木还可替换薄雪与树叶。
        if (previous == BlockMappings.AIR
                || (block == BlockMappings.SPRUCE_LOG && previous != null
                && (previous == BlockMappings.SNOWDIN_SPRUCE_LEAVE
                || (previous.ordinal() >= BlockMappings.SNOW_LEVEL_1.ordinal()
                && previous.ordinal() <= BlockMappings.SNOW_LEVEL_7.ordinal())))) {
            return access.write(block, x, y, z);
        }
        return false;
    }
}
