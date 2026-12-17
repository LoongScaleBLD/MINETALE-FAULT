package cn.jehorstudio.minetale.kernel.dimension.worldgen;

import cn.jehorstudio.minetale.kernel.dimension.DimensionInstance;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Regions;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.StructureCache;
import org.joml.Vector3i;

import java.util.EnumMap;
import java.util.EnumSet;

/**
 * 地底世界生成算法的核心
 * */
public class TreeRingRainbowCakeModel {
    public static Regions selectRegion(int x, int z, long seed){
        Regions result;

        double radius = new Vector3i(x,0,z).length();
        if (radius>=0 && radius<=2000){
            result=Regions.SNOWDIN;
        }else{
            result=Regions.OTHER;
        }

        return result;
    }

    public static StructureCache<?> createRegionStructureCache(int x, int z, long seed, DimensionInstance dimensionInstance){
        Regions region = selectRegion(x, z, seed);
        dimensionInstance.createStructureCacheIfNull(region);
        return dimensionInstance.getStructureCache(region);
    }

    /**一个地区的计算是以区块为单位的，但地区的划分是以块为单位的，处在这种交界处的区块会全部算一遍再合并*/
    public static PipelineContext applyShape(int chunkX, int chunkZ, int minY, int height, long seed) {
        int startX = chunkX * 16;
        int startZ = chunkZ * 16;
        var chunk = new PipelineContext(seed, startX, startZ, minY, height);
        var columnRegions = new Regions[16 * 16];
        var firstRegion = selectRegion(startX, startZ, seed);
        boolean singleRegion = true;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                var region = selectRegion(startX + x, startZ + z, seed);
                columnRegions[x * 16 + z] = region;
                chunk.setRegion((byte) region.ordinal(), startX + x, startZ + z);
                singleRegion &= region == firstRegion;
            }
        }
        if (singleRegion) {
            firstRegion.pipeline().shapePass(chunk);
            return chunk;
        }

        var regionResults = new EnumMap<Regions, PipelineContext>(Regions.class);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                var region = columnRegions[x * 16 + z];
                var result = regionResults.computeIfAbsent(region,
                        selected -> {
                            var context = new PipelineContext(seed, startX, startZ, minY, height);
                            selected.pipeline().shapePass(context);
                            return context;
                        });
                int worldX = startX + x;
                int worldZ = startZ + z;
                chunk.setGroundHeight(result.getGroundHeigh(worldX, worldZ), worldX, worldZ);
                chunk.setMask2D(result.getMask2D(worldX, worldZ), worldX, worldZ);
                for (int y = minY; y < minY + height; y++) {
                    chunk.setBlock(result.getBlock(worldX, y, worldZ), worldX, y, worldZ);
                    chunk.setMask3D(result.getMask3D(worldX, y, worldZ), worldX, y, worldZ);
                }
            }
        }
        return chunk;
    }
    public static void applyFeature(PipelineContext context, WorldgenBlockAccess access) {
        EnumSet<Regions> regions = EnumSet.noneOf(Regions.class);

        for (int x = context.startX; x < context.startX + 16; x++) {
            for (int z = context.startZ; z < context.startZ + 16; z++) {
                regions.add(
                        Regions.values()[context.getRegion(x, z)]
                );
            }
        }

        for (Regions region : regions) {
            region.pipeline().featurePass(context, access);
        }
    }
}
