package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3d;
import org.joml.Vector3dc;

public class JitteredGrid3D {
    private final Hash3D hash;

    public JitteredGrid3D(long seed) {
        hash = new Hash3D(1, seed, new Vector3d());
    }

    public Vector3dc sample(float scale, float randomness, int x, int y, int z) {
        double cx = Math.floor(x / scale);
        double cy = Math.floor(y / scale);
        double cz = Math.floor(z / scale);

        double offsetX = hash.sample(cx, cy, cz);
        double offsetY = hash.sample(cx, cy, cz + 17);
        double offsetZ = hash.sample(cx, cy, cz + 43);

        return new Vector3d(
                (cx + 0.5 + (offsetX - 0.5) * randomness) * scale,
                (cy + 0.5 + (offsetY - 0.5) * randomness) * scale,
                (cz + 0.5 + (offsetZ - 0.5) * randomness) * scale
        );
    }
}