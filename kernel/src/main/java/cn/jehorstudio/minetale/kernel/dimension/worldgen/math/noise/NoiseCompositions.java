package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3d;

/** 使用 PSRD 实现分形叠加、坐标扭曲和解析导数流场；线程局部工作区复用中间向量。 */
final class NoiseCompositions {
    private NoiseCompositions() {}

    private static final class Scratch {
        final Vector3d a = new Vector3d();
        final Vector3d b = new Vector3d();
        final Vector3d c = new Vector3d();
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    static double psrd(int dim, double x, double y, double z, double rotation, Vector3d gradient) {
        return dim == 2
                ? NoiseKernels.psrd2(x, y, 0, 0, 0, 0, rotation, 0, gradient)
                : NoiseKernels.psrd3(x, y, z, 0, 0, 0, rotation, 0, gradient);
    }

    /** mode: 0=fBM, 1=Billow, 2=Ridged, 3=PingPong, 4=Flow。 */
    static double fractal(
            int dim,
            int mode,
            double x,
            double y,
            double z,
            int octaves,
            double lacunarity,
            double roughness,
            double strength,
            double rotation,
            double flowStrength) {
        int count = Math.max(1, Math.min(octaves, 8));
        double persistence = Math.max(0, Math.min(roughness, 1));
        double amplitude = 1, sum = 0, weight = 0;
        Vector3d gradient = mode == 4 ? SCRATCH.get().a : null;
        for (int octave = 0; octave < count; octave++) {
            double n = psrd(dim, x, y, z, mode == 4 ? rotation + octave * 0.7 : 0, gradient);
            double value =
                    switch (mode) {
                        case 1 -> 2 * Math.abs(n) - 1;
                        case 2 -> (1 - Math.abs(n)) * (1 - Math.abs(n));
                        case 3 ->
                                2 * (1 - Math.abs(NoiseSource.modulo((n + 1) * strength, 2) - 1))
                                        - 1;
                        default -> n;
                    };
            sum += amplitude * value;
            weight += amplitude;
            if (mode == 4) {
                x += gradient.x * flowStrength * amplitude;
                y += gradient.y * flowStrength * amplitude;
                z += gradient.z * flowStrength * amplitude;
            }
            x *= lacunarity;
            y *= lacunarity;
            z *= lacunarity;
            amplitude *= persistence;
        }
        return sum / Math.max(weight, 1e-8);
    }

    static double warp(
            int dim,
            boolean twice,
            double x,
            double y,
            double z,
            double strength,
            double frequency) {
        for (int step = 0; step < (twice ? 2 : 1); step++) {
            double qx = x * frequency, qy = y * frequency, qz = z * frequency;
            double s = step == 0 ? strength : strength * 0.5;
            double dx = psrd(dim, qx + 19.1, qy + 73.7, qz + 11.2, 0, null);
            double dy = psrd(dim, qx + 83.4, qy + 29.6, qz + 47.1, 0, null);
            double dz = dim == 2 ? 0 : psrd(dim, qx + 41.2, qy + 97.3, qz + 17.6, 0, null);
            x += s * dx;
            y += s * dy;
            z += s * dz;
        }
        return psrd(dim, x, y, z, 0, null);
    }

    static Vector3d vector(
            int dim,
            boolean bitangent,
            double x,
            double y,
            double z,
            double strength,
            Vector3d dest) {
        Scratch scratch = SCRATCH.get();
        Vector3d a = scratch.a, b = scratch.b, c = scratch.c;
        psrd(dim, x, y, z, 0, a);
        if (dim == 2) return dest.set(a.y, -a.x, 0).mul(strength);
        psrd(dim, x + 19.1, y + 73.7, z + 11.2, 0, b);
        if (bitangent) return a.cross(b, dest).mul(strength);
        psrd(dim, x + 83.4, y + 29.6, z + 47.1, 0, c);
        return dest.set(c.y - b.z, a.z - c.x, b.x - a.y).mul(strength);
    }
}
