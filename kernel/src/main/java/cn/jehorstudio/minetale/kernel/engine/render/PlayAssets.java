package cn.jehorstudio.minetale.kernel.engine.render;

import cn.jehorstudio.minetale.kernel.engine.play.TextureAtlas;
import java.util.Objects;

public record PlayAssets(TextureAtlas atlas) {
    public PlayAssets { Objects.requireNonNull(atlas); }
}
