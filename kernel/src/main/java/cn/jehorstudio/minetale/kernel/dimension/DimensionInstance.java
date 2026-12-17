package cn.jehorstudio.minetale.kernel.dimension;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Regions;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.StructureCache;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin.SnowtownCache;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 运行时的具体的维度实例，在每个集成服务端上有且仅有一个
 * */
public class DimensionInstance {
    public static final long SEED = 1145141919810L;

    private final Map<Long, PipelineContext> chunkCacheMap = new ConcurrentHashMap<>();

    public void cacheChunk(long chunkKey , PipelineContext context){
        context.releaseBlocks();
        chunkCacheMap.put(chunkKey, context);
    }

    public PipelineContext takeChunkCache(long key){
        return chunkCacheMap.remove(key);
    }

    private final Map<Regions, StructureCache<?>> structureCacheMap = new ConcurrentHashMap<>();

    public StructureCache<?> createStructureCacheIfNull(Regions region) {
        return structureCacheMap.computeIfAbsent(region, key -> switch (key) {
            case SNOWDIN -> new SnowtownCache();
            case OTHER -> null;
        });
    }

    public StructureCache<?> getStructureCache(Regions key){
        return structureCacheMap.getOrDefault(key, null);
    }
}
