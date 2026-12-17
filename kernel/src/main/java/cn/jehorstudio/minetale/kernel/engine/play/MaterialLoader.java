package cn.jehorstudio.minetale.kernel.engine.play;

import cn.jehorstudio.minetale.kernel.lib.resource.load.Material;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

public final class MaterialLoader {

    private MaterialLoader() {}

    public static Material loadLabPBR(
            InputStream albedo,
            InputStream normal,
            InputStream pbr
    ) throws IOException {

        if (albedo == null) {
            throw new IOException("缺少Albedo贴图");
        }

        return new Material(
                read(albedo),
                read(normal),
                read(pbr)
        );
    }

    private static BufferedImage read(
            InputStream stream
    ) throws IOException {

        if (stream == null) return null;

        BufferedImage image = ImageIO.read(stream);

        if (image == null) {
            throw new IOException("无法解码材质贴图");
        }

        return image;
    }
}