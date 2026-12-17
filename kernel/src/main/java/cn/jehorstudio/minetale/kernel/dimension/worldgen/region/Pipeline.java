package cn.jehorstudio.minetale.kernel.dimension.worldgen.region;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;

public interface Pipeline {
    void shapePass(PipelineContext context);
    void featurePass(PipelineContext context, WorldgenBlockAccess access);
    void structurePlan(StructureCache<?> cache, int x, int z, long seed);

    default void shapePass(PipelineContext context, Terrain terrain, Material material){
        terrain.process(context);
        material.process(context);
    }

    default void featurePass(PipelineContext context, WorldgenBlockAccess access, Feature feature, Structure structure){
        structure.build(context, access);
        feature.process(context,access);
    }

    default void structurePlan(int x, int z, long seed ,StructureCache<?> cache ,Structure structure){
        structure.plan(cache,x,z,seed);
    };
}
