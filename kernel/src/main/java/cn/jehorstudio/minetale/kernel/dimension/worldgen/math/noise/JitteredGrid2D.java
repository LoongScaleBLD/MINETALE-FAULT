package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector2d;
import org.joml.Vector2dc;
import org.joml.Vector3d;

public class JitteredGrid2D {
    private final Hash2D hash;

    public JitteredGrid2D(long seed) {
        hash = new Hash2D(1, seed, new Vector3d());
    }

    public Vector2dc sample(float scale, float randomness, int x, int z) {
        double cx = Math.floor(x / scale);
        double cz = Math.floor(z / scale);

        double offsetX = hash.sample(cx,0 ,cz);
        double offsetZ = hash.sample(cx, 0,cz + 43);

        return new Vector2d(
                (cx + 0.5 + (offsetX - 0.5) * randomness) * scale,
                (cz + 0.5 + (offsetZ - 0.5) * randomness) * scale
        );
    }
}