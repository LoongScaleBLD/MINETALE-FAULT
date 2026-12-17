package cn.jehorstudio.minetale.kernel.dimension.worldgen.region;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;

public interface Structure {
    void plan(StructureCache<?> cache, int x, int z, long seed);
    void build(PipelineContext context, WorldgenBlockAccess access);
}
