package cn.jehorstudio.minetale.kernel.lib.resource;

/**
 * 纹理资源路径，相对于 classpath 根目录（源码中的 resources 目录）。
 * 路径统一使用正斜杠，包含 assets 前缀和文件扩展名。
 */
public final class Sprite {
    private static final String ROOT = "assets/texture/";

    private Sprite() {}

    /** 方块材质纹理 */
    public static final class material {
        private static final String ROOT = Sprite.ROOT + "material/";

        public static final String GEO_ROCK = ROOT + "geo_rock.png";
        public static final String RUIN_BRICK = ROOT + "ruin_brick.png";
        public static final String FRIGID_ROCK = ROOT + "frigid_rock.png";

        private material() {}
    }

    /** 精灵图纹理 */
    public static final class sprite {
        private static final String ROOT = Sprite.ROOT + "sprite/";

        public static final String SOUL = ROOT + "soul.png";

        private sprite() {}
    }
}
