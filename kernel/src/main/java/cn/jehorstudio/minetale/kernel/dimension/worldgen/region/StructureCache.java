package cn.jehorstudio.minetale.kernel.dimension.worldgen.region;

public interface StructureCache<T> {
    T createOrContinue(int x, int z, long seed);

    default long toKey(int x, int z, int gridSize) {
        int gridX = Math.floorDiv(x, gridSize);
        int gridZ = Math.floorDiv(z, gridSize);

        return (gridX & 0xFFFFFFFFL) | ((long) gridZ << 32);
    }
}
