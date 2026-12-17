package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.BlockMappings;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.Lot;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Regions;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Structure;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.StructureCache;

public class Snowtown implements Structure {
    // 用于排除狭长边角用地和零碎短路段，尺寸按完整 Lot 判断。
    private static final int MIN_ROAD_LOT_SIDE = 4;
    private static final int MIN_ROAD_LOT_AREA = 32;
    private static final int MIN_ROAD_LENGTH = 6;
    private static final int TILE = SnowtownCache.MIN_TILE_SCALE;
    private static final int TILES = 16 / TILE + 2;
    private static final int BLOCKS = TILES * TILE;

    @Override
    public void plan(StructureCache<?> cache, int x, int z, long seed) {
        SnowtownCache.CacheContext context = (SnowtownCache.CacheContext) cache.createOrContinue(x, z, seed);
        context.writeCache();
    }

    @Override
    public void build(PipelineContext context, WorldgenBlockAccess access) {
        var cache = (SnowtownCache) context.dimensionInstance.getStructureCache(Regions.SNOWDIN);
        if (cache == null) return;

        int startX = context.startX - TILE, startZ = context.startZ - TILE;
        Lot[] owners = new Lot[TILES * TILES];
        short[] heights = new short[TILES * TILES];
        boolean hasLots = false;
        int scale = SnowtownCache.SNOWTOWN_CACHE_SCALE;
        for (int cx = Math.floorDiv(startX, scale); cx <= Math.floorDiv(startX + BLOCKS - 1, scale); cx++) {
            for (int cz = Math.floorDiv(startZ, scale); cz <= Math.floorDiv(startZ + BLOCKS - 1, scale); cz++) {
                var planned = cache.createOrContinue(cx * scale, cz * scale, context.seed);
                planned.writeCache();
                for (var entry : planned.lotsByY().entrySet()) {
                    short y = entry.getKey();
                    if (y < context.minY || y >= context.minY + context.height) continue;
                    for (Lot lot : entry.getValue()) {
                        if (Math.min(lot.width(), lot.depth()) < MIN_ROAD_LOT_SIDE
                                || lot.width() * lot.depth() < MIN_ROAD_LOT_AREA) continue;
                        int fromX = Math.max(startX, lot.x()), fromZ = Math.max(startZ, lot.z());
                        int endX = Math.min(startX + BLOCKS, lot.x() + lot.width());
                        int endZ = Math.min(startZ + BLOCKS, lot.z() + lot.depth());
                        if (fromX >= endX || fromZ >= endZ) continue;
                        hasLots = true;
                        for (int x = (fromX - startX) / TILE; x < (endX - startX) / TILE; x++) {
                            for (int z = (fromZ - startZ) / TILE; z < (endZ - startZ) / TILE; z++) {
                                int index = x * TILES + z;
                                owners[index] = lot;
                                heights[index] = y;
                            }
                        }
                    }
                }
            }
        }
        if (!hasLots) return;

        // 每对相邻栅格比较一次，通过后在公共边界两侧各铺一格。
        boolean[] roads = new boolean[BLOCKS * BLOCKS];
        for (int x = 0; x < TILES; x++) {
            for (int z = 0; z < TILES; z++) {
                int index = x * TILES + z;
                if (owners[index] == null) continue;
                if (x + 1 < TILES && sharesRoad(owners, heights, index, index + TILES, true)) {
                    int edge = (x + 1) * TILE * BLOCKS + z * TILE;
                    for (int k = 0; k < TILE; k++) roads[edge + k] = roads[edge - BLOCKS + k] = true;
                }
                if (z + 1 < TILES && sharesRoad(owners, heights, index, index + 1, false)) {
                    int edge = x * TILE * BLOCKS + (z + 1) * TILE;
                    for (int k = 0; k < TILE; k++) roads[edge + k * BLOCKS] = roads[edge - 1 + k * BLOCKS] = true;
                }
            }
        }

        for (int x = TILE; x < TILE + 16; x++) {
            for (int z = TILE; z < TILE + 16; z++) {
                int tile = x / TILE * TILES + z / TILE;
                if (owners[tile] == null) continue;
                if (!roads[x * BLOCKS + z] && !isRoadCorner(roads, owners, heights, x, z)) continue;
                int worldX = startX + x, worldZ = startZ + z;
                if (context.getRegion(worldX, worldZ) == Regions.SNOWDIN.ordinal()) {
                    access.write(BlockMappings.ANDESITE, worldX, heights[tile], worldZ);
                }
            }
        }
    }

    private static boolean isRoadCorner(boolean[] roads, Lot[] owners, short[] heights, int x, int z) {
        int tile = x / TILE * TILES + z / TILE;
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                if (!roads[(x + dx) * BLOCKS + z] || !roads[x * BLOCKS + z + dz]
                        || !roads[(x + dx) * BLOCKS + z + dz]) continue;
                int diagonal = (x + dx) / TILE * TILES + (z + dz) / TILE;
                if (owners[diagonal] != owners[tile]
                        && heights[(x + dx) / TILE * TILES + z / TILE] == heights[tile]
                        && heights[x / TILE * TILES + (z + dz) / TILE] == heights[tile]
                        && heights[diagonal] == heights[tile]) return true;
            }
        }
        return false;
    }

    private static boolean sharesRoad(Lot[] owners, short[] heights, int first, int second, boolean alongZ) {
        Lot a = owners[first], b = owners[second];
        if (b == null || a == b || heights[first] != heights[second]) return false;
        int length = alongZ
                ? Math.min(a.z() + a.depth(), b.z() + b.depth()) - Math.max(a.z(), b.z())
                : Math.min(a.x() + a.width(), b.x() + b.width()) - Math.max(a.x(), b.x());
        return length >= MIN_ROAD_LENGTH;
    }
}
