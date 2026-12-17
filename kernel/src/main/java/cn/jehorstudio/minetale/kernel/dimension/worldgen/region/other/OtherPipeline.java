package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.other;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Pipeline;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.StructureCache;

public class OtherPipeline implements Pipeline {
    @Override
    public void shapePass(PipelineContext context) {
        shapePass(context, new OtherTerrain(), new OtherMaterial());
    }

    @Override
    public void featurePass(PipelineContext context, WorldgenBlockAccess access) {
        featurePass(context, access, new OtherFeature(), new OtherStructure());
    }

    @Override
    public void structurePlan(StructureCache<?> cache, int x, int z, long seed) {

    }
}
