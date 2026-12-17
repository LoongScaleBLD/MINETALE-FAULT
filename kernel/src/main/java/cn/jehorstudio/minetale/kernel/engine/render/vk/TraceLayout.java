package cn.jehorstudio.minetale.kernel.engine.render.vk;

import static java.lang.Math.*;

/** 与 shadow_bounds.glsl 的 std430 头和尾区一致。BufferRange 单位为字节 */
public record TraceLayout(int shadowLights, int faceSize, long reflectionTiles) {
    // 每盏灯六层。8 × 160²、16 × 112²、32 × 80² 共用同一容量上限
    public static final int SHADOW_LIGHTS = 32;
    public static final int LIGHT_TILE_SIZE = 16;
    public static final int LIGHTS_PER_MASK = 128;
    public static final int FOG_LIGHTS = 32;
    private static final int FOG_COUNTERS = 8192;
    private static final int FOG_REFERENCES = 96;
    private static final int FOG_FACE_WORDS = 3 * 4;
    private static final long PROJECTIONS = 32 + 786432L * 48;
    private static final long PROJECTION_BYTES = 65535L * 16 * 8;
    private static final long ENTRIES = PROJECTIONS + PROJECTION_BYTES;
    public record BufferRange(long offset, long bytes) {}

    // 雾区按灯和世界盒的实际数量划分。前端是裁剪面与引用，尾部留给稀疏补算
    public record FogGrid(int lights, int sectors, int references) {
        public boolean coversAll(int lamps, int boxes) {
            // 单灯、双灯变体用引用步长反推投影面数，要求恰好每个面一个引用。
            return boxes == 0 || (lamps == lights && 6L * boxes == references);
        }

        public BufferRange counters() {
            return new BufferRange(PROJECTIONS, 16 + lights * sectors * 4L);
        }
    }

    public static FogGrid fogGrid(int lamps, int boxes, long sparsePixels) {
        if (lamps == 0 || boxes == 0) return new FogGrid(0, 0, 0);
        long words = PROJECTION_BYTES / 4 - 4 - FOG_COUNTERS;
        // 预留每 32 个像素一个补算位置，最多占四分之一空间。队列溢出时由全屏路径覆盖
        long available = words - min(words / 4, ceilDiv(sparsePixels, 32));
        long faces = 6L * boxes;
        // 超过 16 位的灯号保留完整索引，每个推送字只放一盏灯
        int maximum = lamps > 65536 ? FOG_LIGHTS / 2 : FOG_LIGHTS;
        // 多灯场景只够投影一盏时，单独构建的开销难以摊薄，强光交替还会反复换槽
        int minimum = lamps > 2 ? 2 : 1;
        for (int count = min(lamps, maximum); count >= minimum; --count) {
            int sectors = count <= 16 ? 512 : 256;
            int bins = count * sectors;
            long free = available - count * faces * FOG_FACE_WORDS;
            if (free < bins * min(FOG_REFERENCES, faces)) continue;
            // 少灯时可借用全部引用池，足够覆盖六面最坏情况后归还剩余空间
            int refs = (int) min(faces, min(free, (long) FOG_REFERENCES * FOG_COUNTERS) / bins);
            return new FogGrid(count, sectors, refs);
        }
        return new FogGrid(0, 0, 0);
    }

    public TraceLayout {
        int capacity = switch (faceSize) {
            case 160 -> 8;
            case 112 -> 16;
            case 80 -> SHADOW_LIGHTS;
            default -> throw new IllegalArgumentException("阴影方向格边长越界");
        };
        if (shadowLights < 0 || shadowLights > capacity || reflectionTiles < 0)
            throw new IllegalArgumentException("阴影布局越界");
    }

    public static TraceLayout of(int lights, long tiles) {
        return new TraceLayout(lights, preferredSize(lights), tiles);
    }

    private static int preferredSize(int lights) {
        return lights > 16 ? 80 : lights > 8 ? 112 : 160;
    }

    boolean hasReserve() {
        return faceSize < preferredSize(shadowLights);
    }

    // 超出档位立即扩容。回收时仅在下一档的上侧 1/4 区间保留余量。
    public static TraceLayout fit(int lights, long tiles, TraceLayout current) {
        if (current != null && ((current.faceSize == 80 && lights > 12 && lights <= 16) ||
                (current.faceSize == 112 && lights > 6 && lights <= 8))) {
            return new TraceLayout(lights, current.faceSize, tiles);
        }
        return of(lights, tiles);
    }

    public long cells() { return (long) shadowLights * 6 * faceSize * faceSize; }
    public BufferRange command(int index) {
        if (index < 0 || index > 1) throw new IndexOutOfBoundsException(index);
        return new BufferRange(16L * index, 12);
    }
    // 分块主着色的间接命令和计数，其后每个 2×2 块占一字。
    public BufferRange tileHeader() { return new BufferRange(PROJECTIONS, 16); }
    public boolean fitsTiles(int w, int h) {
        long blocks = (w / 2L + 1) * (h / 2L + 1);
        return w <= 65535 && h <= 65535 && blocks <= (PROJECTION_BYTES - 16) / 4;
    }
    // 雾与阴影构建已结束。主着色的灯表和 2×2 补算队列互斥，共用投影区
    public boolean fitsLightMasks(int width, int height, int lights) {
        long tiles = (long) ceilDiv(width, LIGHT_TILE_SIZE) * ceilDiv(height, LIGHT_TILE_SIZE);
        int layers = ceilDiv(lights, LIGHTS_PER_MASK);
        return layers > 0 && layers <= 65535 && tiles <= PROJECTION_BYTES / (16L * layers);
    }
    // 计数阶段借用格游标和引用池的首段保存远、近界，分配完成后原地复用。
    public BufferRange gridScratch() { return new BufferRange(ENTRIES, (3 * cells() + 1) * 4); }
    public BufferRange volumeGrid() { return new BufferRange(ENTRIES, (cells() * 16 + 1) * 4); }
    public BufferRange reflectionBounds() { return new BufferRange(ENTRIES + volumeGrid().bytes, multiplyExact(reflectionTiles, 32L)); }
    // 8 灯起共用满档容量。否则 9 灯回到 8 灯时细格反而更大，需要同时持有新旧两块缓冲。
    // 逻辑区间仍按实际格数排列，额外容量留在反射射线束之后。
    public long requiredBytes() {
        var capacity = shadowLights < 8 ? this : of(SHADOW_LIGHTS, reflectionTiles);
        var tail = capacity.reflectionBounds();
        return addExact(tail.offset, tail.bytes);
    }
}
