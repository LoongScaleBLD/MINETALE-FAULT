package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Pipeline;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.StructureCache;

public class SnowdinPipeline implements Pipeline {
    @Override
    public void shapePass(PipelineContext context) {
        shapePass(context, new SnowdinTerrain(), new SnowdinMaterial());
    }

    @Override
    public void featurePass(PipelineContext context, WorldgenBlockAccess access) {
        featurePass(context,access, new SnowdinFeature(), new Snowtown());
    }

    @Override
    public void structurePlan(StructureCache<?> cache, int x, int z, long seed) {
        structurePlan(x,z,seed,cache,new Snowtown());
    }
}
