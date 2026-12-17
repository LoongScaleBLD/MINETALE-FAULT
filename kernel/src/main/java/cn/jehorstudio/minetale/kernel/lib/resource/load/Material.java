package cn.jehorstudio.minetale.kernel.lib.resource.load;

import java.awt.image.BufferedImage;
import java.util.Objects;

public record Material(
        BufferedImage albedo,
        BufferedImage normal,
        BufferedImage pbr
) {

    /** 程序化几何使用的默认材质 */
    public static final Material WHITE;

    static {
        var image = new BufferedImage(
                1, 1,
                BufferedImage.TYPE_INT_ARGB
        );

        image.setRGB(0, 0, 0xFFFFFFFF);

        WHITE = new Material(image);
    }

    public Material(BufferedImage albedo) {
        this(albedo, null, null);
    }

    public Material {
        Objects.requireNonNull(albedo);

        validateSize(albedo, normal);
        validateSize(albedo, pbr);
    }

    private static void validateSize(
            BufferedImage albedo,
            BufferedImage image
    ) {
        if (image == null) return;

        if (image.getWidth() != albedo.getWidth()
                || image.getHeight() != albedo.getHeight()) {

            throw new IllegalArgumentException(
                    "材质贴图尺寸不一致"
            );
        }
    }
}