package cn.jehorstudio.minetale.kernel.dimension.worldgen.region;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;

public interface Feature {
    void process(PipelineContext context, WorldgenBlockAccess access);
}
