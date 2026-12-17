package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.Hash2D;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.StructureCache;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.GreedyLotMerge;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.Lot;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin.lib.RegretTileRecovery;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class SnowtownCache implements StructureCache<SnowtownCache.CacheContext> {
    public static final int SNOWTOWN_CACHE_SCALE = 256;
    public static final int MIN_TILE_SCALE = 4;
    public static final float POSSIBILITY_OF_SAMPLE =.5f;
    public static final int SUCCESS_COUNT = 3;

    private final Map<Long, CacheContext> snowtownCacheMap = new ConcurrentHashMap<>();

    @Override
    public CacheContext createOrContinue(int x, int z, long seed) {
        int startX = Math.floorDiv(x, SNOWTOWN_CACHE_SCALE) * SNOWTOWN_CACHE_SCALE;
        int startZ = Math.floorDiv(z, SNOWTOWN_CACHE_SCALE) * SNOWTOWN_CACHE_SCALE;

        long key = toKey(x, z, SNOWTOWN_CACHE_SCALE);

        return snowtownCacheMap.computeIfAbsent(
                key, k -> new CacheContext(startX, startZ, seed)
        );
    }

    public class CacheContext {
        private final int startX,startZ;

        private final long seed;
        public long seed(){return seed;}

        CacheContext(int startX, int startZ, long seed){
            this.startX=startX;
            this.startZ=startZ;
            this.seed=seed;
        }

        private Map<Short, List<Lot>> lotsByY = Map.of();

        private boolean planned = false;

        public synchronized Map<Short, List<Lot>> lotsByY(){return lotsByY;}

        public synchronized void writeCache(){
            if (planned) return;

            //蒙特卡洛采样阶段，获取激活栅格与台地高度信息
            var recovery = new RegretTileRecovery(startX, startZ, seed);

            Hash2D monteCarlo = new Hash2D(1,seed,new Vector3d());

            if (SNOWTOWN_CACHE_SCALE%MIN_TILE_SCALE!=0){
                throw new IllegalArgumentException("SNOWTOWN_CACHE_SCALE必须能整除MIN_TILE_SCALE");
            }

            int tilesPerAxis = SNOWTOWN_CACHE_SCALE / MIN_TILE_SCALE;
            Map<Short, boolean[]> result = new HashMap<>();

            for (int x = startX; x < startX + SNOWTOWN_CACHE_SCALE; x += MIN_TILE_SCALE) {
                for (int z = startZ; z < startZ + SNOWTOWN_CACHE_SCALE; z += MIN_TILE_SCALE) {

                    // 每个最小栅区独立统计
                    Map<Short, Integer> hitsByY = new HashMap<>();

                    int tileX = (x - startX) / MIN_TILE_SCALE;
                    int tileZ = (z - startZ) / MIN_TILE_SCALE;
                    int index = tileX * tilesPerAxis + tileZ;

                    sampleTile:
                    for (int localX = 0; localX < MIN_TILE_SCALE; localX++) {
                        for (int localZ = 0; localZ < MIN_TILE_SCALE; localZ++) {
                            int worldX = x + localX;
                            int worldZ = z + localZ;

                            if (monteCarlo.sample(worldX, 0, worldZ) > POSSIBILITY_OF_SAMPLE) continue;
                            int sampledHeight = recovery.sample(index, localX, localZ);
                            if (sampledHeight == RegretTileRecovery.INVALID_HEIGHT) continue;
                            short y = (short) sampledHeight;

                            if (hitsByY.merge(y, 1, Integer::sum) >= SUCCESS_COUNT) {
                                result.computeIfAbsent(
                                        y,
                                        ignored -> new boolean[tilesPerAxis * tilesPerAxis]
                                )[index] = true;

                                break sampleTile;
                            }
                        }
                    }
                }
            }

            // 每个高度独立执行最大有效矩形优先的贪婪合并
            Map<Short, List<Lot>> lots = new HashMap<>();

            for (var entry : result.entrySet()) {
                short y = entry.getKey();
                boolean[] activation = recovery.recover(entry.getValue(), y);

                List<Lot> merged = GreedyLotMerge.merge(
                        activation,
                        startX,
                        startZ,
                        MIN_TILE_SCALE,
                        SNOWTOWN_CACHE_SCALE
                );

                lots.put(y, merged);
            }

            lotsByY = Map.copyOf(lots);
            planned = true;
        }
    }
}
