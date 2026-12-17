package cn.jehorstudio.minetale.kernel.dimension.worldgen;

public interface WorldgenBlockAccess {
    BlockMappings read(int x, int y, int z);

    boolean write(BlockMappings block,int x, int y, int z);
}
