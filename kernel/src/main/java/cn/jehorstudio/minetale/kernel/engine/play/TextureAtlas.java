package cn.jehorstudio.minetale.kernel.engine.play;

import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.GeometryLoader;
import cn.jehorstudio.minetale.kernel.lib.resource.load.Material;

import java.awt.image.BufferedImage;
import java.util.*;

public final class TextureAtlas {

    private static final int MAX_SIZE = 16384;
    private static final int DEFAULT_NORMAL = 0xFF8080FF;
    private static final int DEFAULT_PBR = 0xFF000000;

    private static final class Slot {

        final Material material;

        final int width;
        final int height;

        int x;
        int y;

        Slot(Material material) {

            this.material = material;

            width = powerOfTwo(
                    material.albedo().getWidth()
            );

            height = powerOfTwo(
                    material.albedo().getHeight()
            );
        }

        int maxLevel() {
            return Integer.numberOfTrailingZeros(
                    Math.min(width, height)
            );
        }
    }

    /** GPU坐标系下的原始纹理区域 */
    public record Region(
            int x,
            int y,
            int width,
            int height
    ) {}

    private final List<Material> levels;

    private final Map<Material, Region> regions;

    private TextureAtlas(
            List<Material> levels,
            Map<Material, Region> regions
    ) {

        this.levels = List.copyOf(levels);

        this.regions = Collections.unmodifiableMap(
                regions
        );
    }

    public List<Material> levels() {
        return levels;
    }

    public Material base() {
        return levels.getFirst();
    }

    /** 按 atlasFetch 的像素地址检查所有可能参与混合的层。坐标原点位于图集左下角。 */
    public Set<Region> opaqueRegions() {
        Set<Region> result = new HashSet<>();
        for (Region region : regions.values()) {
            if (opaque(region)) result.add(region);
        }
        return Set.copyOf(result);
    }

    private boolean opaque(Region region) {
        int last = 32 - Integer.numberOfLeadingZeros(Math.min(region.width, region.height) - 1);
        for (int level = 0; level <= last; level++) {
            BufferedImage image = levels.get(level).albedo();
            int x1 = (region.x + region.width - 1) >> level;
            int y1 = (region.y + region.height - 1) >> level;
            for (int y = region.y >> level; y <= y1; y++) {
                for (int x = region.x >> level; x <= x1; x++) {
                    if ((image.getRGB(x, image.getHeight() - 1 - y) >>> 24) != 255) return false;
                }
            }
        }
        return true;
    }

    public Region region(Material material) {

        var region = regions.get(material);

        if (region == null) {
            throw new IllegalArgumentException(
                    "材质未被收录至Play Atlas"
            );
        }

        return region;
    }

    /** 收集整个Play可能使用的材质 */
    public static TextureAtlas compile(
            Set<Model.Geckolib> models
    ) {

        List<Material> materials = new ArrayList<>();

        materials.add(Material.WHITE);

        // 按枚举顺序收集，保证图集布局稳定
        for (var model : Model.Geckolib.values()) {

            if (!models.contains(model)) continue;

            materials.add(
                    GeometryLoader.loadCached(model)
                            .material()
            );
        }

        return build(materials);
    }

    public static TextureAtlas build(
            Collection<Material> materials
    ) {

        Set<Material> unique =
                Collections.newSetFromMap(
                        new IdentityHashMap<>()
                );

        List<Slot> slots = new ArrayList<>();

        long area = 0;

        int minWidth = 1;

        for (var material : materials) {

            Objects.requireNonNull(material);

            if (!unique.add(material)) continue;

            var slot = new Slot(material);

            slots.add(slot);

            area += (long) slot.width * slot.height;

            minWidth = Math.max(
                    minWidth, slot.width
            );
        }

        if (slots.isEmpty()) {
            throw new IllegalArgumentException(
                    "Atlas不能为空"
            );
        }

        slots.sort(
                Comparator
                        .comparingInt((Slot s) -> s.height)
                        .thenComparingInt(s -> s.width)
                        .reversed()
        );

        int width = powerOfTwo(
                Math.max(
                        minWidth,
                        (int) Math.ceil(Math.sqrt(area))
                )
        );

        int height;

        while (true) {

            int usedHeight = pack(slots, width);

            if (usedHeight <= MAX_SIZE) {
                height = powerOfTwo(usedHeight);
                break;
            }

            if (width >= MAX_SIZE) {
                throw new IllegalArgumentException(
                        "Atlas尺寸超出限制"
                );
            }

            width *= 2;
        }

        int maxLevel = 0;

        Map<Material, Region> regions =
                new IdentityHashMap<>();

        for (var slot : slots) {

            // BufferedImage从顶部开始计数，
            // OpenGL从底部开始计数
            int bottom = height
                    - slot.y
                    - slot.height;

            regions.put(
                    slot.material,
                    new Region(
                            slot.x,
                            bottom,
                            slot.material.albedo().getWidth(),
                            slot.material.albedo().getHeight()
                    )
            );

            maxLevel = Math.max(
                    maxLevel,
                    slot.maxLevel()
            );
        }

        List<Material> levels = new ArrayList<>();

        for (int level = 0;
             level <= maxLevel;
             level++) {

            int w = Math.max(1, width >> level);
            int h = Math.max(1, height >> level);

            levels.add(new Material(
                    createImage(w, h),
                    createImage(w, h),
                    createImage(w, h)
            ));
        }

        Material base = levels.getFirst();

        for (var slot : slots) {

            writeBase(
                    base.albedo(),
                    slot,
                    slot.material.albedo(),
                    0xFFFFFFFF
            );

            writeBase(
                    base.normal(),
                    slot,
                    slot.material.normal(),
                    DEFAULT_NORMAL
            );

            writeBase(
                    base.pbr(),
                    slot,
                    slot.material.pbr(),
                    DEFAULT_PBR
            );

            for (int level = 1;
                 level <= slot.maxLevel();
                 level++) {

                Material previous = levels.get(level - 1);
                Material current = levels.get(level);

                downsample(
                        previous.albedo(),
                        current.albedo(),
                        slot, level,
                        TextureAtlas::average
                );

                downsample(
                        previous.normal(),
                        current.normal(),
                        slot, level,
                        TextureAtlas::averageLinear
                );

                downsample(
                        previous.pbr(),
                        current.pbr(),
                        slot, level,
                        TextureAtlas::averagePBR
                );
            }
        }

        return new TextureAtlas(levels, regions);
    }

    private static BufferedImage createImage(
            int width,
            int height
    ) {

        return new BufferedImage(
                width,
                height,
                BufferedImage.TYPE_INT_ARGB
        );
    }

    /** 将原始纹理写入区域，向右和上方延伸边缘像素 */
    private static void writeBase(
            BufferedImage atlas,
            Slot slot,
            BufferedImage image,
            int fallback
    ) {

        int w = slot.material.albedo().getWidth();
        int h = slot.material.albedo().getHeight();

        int paddingTop = slot.height - h;

        for (int y = 0; y < slot.height; y++) {

            int sy = Math.clamp(
                    y - paddingTop, 0, h - 1
            );

            for (int x = 0; x < slot.width; x++) {

                int sx = Math.min(x, w - 1);

                atlas.setRGB(
                        slot.x + x,
                        slot.y + y,
                        image == null
                                ? fallback
                                : image.getRGB(sx, sy)
                );
            }
        }
    }

    @FunctionalInterface
    private interface PixelAverage {

        int apply(int a, int b, int c, int d);
    }

    /** 仅在当前纹理区域内部生成下一层Mipmap */
    private static void downsample(
            BufferedImage previous,
            BufferedImage current,
            Slot slot,
            int level,
            PixelAverage average
    ) {

        int x0 = slot.x >> level;
        int y0 = slot.y >> level;

        int w = slot.width >> level;
        int h = slot.height >> level;

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {

                int sx = (x0 + x) * 2;
                int sy = (y0 + y) * 2;

                int a = previous.getRGB(sx, sy);
                int b = previous.getRGB(sx + 1, sy);
                int c = previous.getRGB(sx, sy + 1);
                int d = previous.getRGB(sx + 1, sy + 1);

                current.setRGB(
                        x0 + x,
                        y0 + y,
                        average.apply(a, b, c, d)
                );
            }
        }
    }

    private static int averageLinear(
            int a, int b, int c, int d
    ) {

        int result = 0;

        for (int shift = 0;
             shift <= 24;
             shift += 8) {

            int value = (
                    ((a >>> shift) & 255)
                            + ((b >>> shift) & 255)
                            + ((c >>> shift) & 255)
                            + ((d >>> shift) & 255)
                            + 2
            ) / 4;

            result |= value << shift;
        }

        return result;
    }

    private static int decodeEmission(int pixel) {
        int a = pixel >>> 24;

        return a == 255 ? 0 : a;
    }

    private static int averagePBR(
            int a, int b, int c, int d
    ) {

        int rgb = averageLinear(a, b, c, d)
                & 0x00FFFFFF;

        int emission = (
                decodeEmission(a)
                        + decodeEmission(b)
                        + decodeEmission(c)
                        + decodeEmission(d)
                        + 2
        ) / 4;

        return rgb | (
                (emission == 0 ? 255 : emission) << 24
        );
    }

    /** 按高度降序排列，并保证区域位置对齐 */
    private static int pack(
            List<Slot> slots,
            int width
    ) {

        int x = 0;
        int y = 0;

        int rowHeight = 0;

        for (var slot : slots) {

            int alignedX =
                    (x + slot.width - 1)
                            & -slot.width;

            if (alignedX + slot.width > width) {

                y += rowHeight;

                alignedX = 0;
                rowHeight = 0;
            }

            slot.x = alignedX;
            slot.y = y;

            x = alignedX + slot.width;

            rowHeight = Math.max(
                    rowHeight,
                    slot.height
            );
        }

        return y + rowHeight;
    }

    /** RGB在线性空间中平均，Alpha直接平均 */
    private static int average(
            int a, int b, int c, int d
    ) {

        int alpha = (
                (a >>> 24)
                        + (b >>> 24)
                        + (c >>> 24)
                        + (d >>> 24)
                        + 2
        ) / 4;

        int result = alpha << 24;

        for (int shift = 0;
             shift <= 16;
             shift += 8) {

            double linear = (
                    decode((a >>> shift) & 255)
                            + decode((b >>> shift) & 255)
                            + decode((c >>> shift) & 255)
                            + decode((d >>> shift) & 255)
            ) * 0.25;

            result |= encode(linear) << shift;
        }

        return result;
    }

    private static double decode(int value) {

        double x = value / 255.0;

        return x <= 0.04045
                ? x / 12.92
                : Math.pow(
                (x + 0.055) / 1.055,
                2.4
        );
    }

    private static int encode(double value) {

        double x = value <= 0.0031308
                ? value * 12.92
                : 1.055 * Math.pow(
                value, 1.0 / 2.4
        ) - 0.055;

        return Math.clamp(
                (int) Math.round(x * 255),
                0, 255
        );
    }

    private static int powerOfTwo(int value) {

        if (value <= 0 || value > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "非法的Atlas尺寸: " + value
            );
        }

        if (value == 1) return 1;

        return Integer.highestOneBit(value - 1) << 1;
    }
}