package cn.jehorstudio.minetale.kernel.dimension.worldgen.region;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin.SnowdinPipeline;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.other.OtherPipeline;

public enum Regions {
    SNOWDIN(
            new SnowdinPipeline()
    ),
    OTHER(
            new OtherPipeline()
    );

    private final Pipeline pipeline;

    Regions(
            Pipeline pipeline
    ){
        this.pipeline=pipeline;
    };

    public Pipeline pipeline(){return pipeline;};
}
