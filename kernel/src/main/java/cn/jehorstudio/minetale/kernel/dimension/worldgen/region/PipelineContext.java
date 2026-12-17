package cn.jehorstudio.minetale.kernel.dimension.worldgen.region;

import cn.jehorstudio.minetale.kernel.dimension.DimensionInstance;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.BlockMappings;

import java.util.Arrays;

/**调用中始终使用世界坐标*/
public class PipelineContext {
    public static final short NO_GROUND_HEIGHT = Short.MAX_VALUE;

    public DimensionInstance dimensionInstance;
    public final long seed;
    public final int height;
    public final int startX;
    public final int startZ;
    public final int minY;

    private byte[] blocks;
    private final byte[] masks3D;
    private final byte[] masks2D;
    private final byte[] regions;
    private final short[] groundHeights;

    public PipelineContext(long seed, int startX, int startZ, int minY, int height){
        this.seed=seed;
        this.height=height;
        this.startX=startX;
        this.startZ=startZ;
        this.minY=minY;

        blocks=new byte[16*16*height];
        masks3D=new byte[16*16*height];
        masks2D=new byte[16*16];
        regions=new byte[16*16];
        groundHeights=new short[16*16];
        Arrays.fill(groundHeights, Short.MAX_VALUE);
    }

    private static final BlockMappings[] VALUES = BlockMappings.values();

    public void setBlock(BlockMappings block, int x, int y, int z) {
        blocks[index(x, y, z)] =
                (byte) (block == null ? 0 : block.ordinal() + 1);
    }

    public BlockMappings getBlock(int x, int y, int z) {
        int id = Byte.toUnsignedInt(blocks[index(x, y, z)]);
        return id == 0 ? null : VALUES[id - 1];
    }

    public void setMask3D(byte mask, int x, int y, int z){
        masks3D[index(x, y, z)]=mask;
    }
    public byte getMask3D(int x, int y, int z){
        return masks3D[index(x,y,z)];
    }
    public void addMask3D(byte mask, int x, int y, int z){
        masks3D[index(x, y, z)] |=mask;
    }

    public void setMask2D(byte mask, int x, int z){
        masks2D[columnIndex(x,z)]=mask;
    }
    public byte getMask2D(int x, int z){
        return masks2D[columnIndex(x,z)];
    }
    public void addMask2D(byte mask, int x, int z){
        masks2D[columnIndex(x,z)] |=mask;
    }

    public void setRegion(byte region, int x, int z){
        regions[columnIndex(x,z)]=region;
    }

    public byte getRegion(int x, int z){
        return regions[columnIndex(x,z)];
    }

    public void setGroundHeight(short height, int x, int z){
        groundHeights[columnIndex(x,z)]=height;
    }
    public short getGroundHeigh(int x,int z){
        return groundHeights[columnIndex(x,z)];
    }

    private int index(int x, int y, int z) {
        return columnIndex(x, z) * height + (y - minY);
    }

    private int columnIndex(int x, int z) {
        return (x - startX) * 16 + (z - startZ);
    }

    public long seed(){return seed;}

    public void releaseBlocks(){
        blocks=null;
    }
}
