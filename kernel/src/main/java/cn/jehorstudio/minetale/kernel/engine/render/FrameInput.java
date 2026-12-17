package cn.jehorstudio.minetale.kernel.engine.render;

import cn.jehorstudio.minetale.kernel.engine.render.data.RenderSnapshot;
import cn.jehorstudio.minetale.kernel.engine.render.display.Extent;

import java.util.Objects;

public record FrameInput(RenderSnapshot previous, RenderSnapshot current, float alpha, Extent extent) {
    public FrameInput {
        Objects.requireNonNull(current);
        Objects.requireNonNull(extent);
        if (!(alpha >= 0 && alpha <= 1)) throw new IllegalArgumentException("快照插值超出范围");
    }
}
