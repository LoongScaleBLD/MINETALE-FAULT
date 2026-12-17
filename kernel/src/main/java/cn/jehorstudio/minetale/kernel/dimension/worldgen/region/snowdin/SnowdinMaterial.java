package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.BlockMappings;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.Hash3D;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.JitteredGrid3D;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.Value2D;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.Value3D;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Material;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Regions;
import org.joml.Vector3d;

public class SnowdinMaterial implements Material {
    public static final short PlainPoolLevel = -78;
    public static final float ICE_FEATURE_RADIUS = 9;
    public static final float DISTURBANCE_STRENGTH = 32;
    private static final BlockMappings[] BLOCKS = BlockMappings.values();

    @Override
    public void process(PipelineContext context) {
        Value2D snowNoise = new Value2D(.1f, context.seed, new Vector3d());
        Value3D smoothNoise = new Value3D(.2f, context.seed, new Vector3d());
        JitteredGrid3D grid = new JitteredGrid3D(context.seed);
        Hash3D possibility = new Hash3D(1, context.seed, new Vector3d());
        int maxY = context.minY + context.height - 1;
        int ceilingMaxY = Math.min(140, maxY);

        for (int x=context.startX;x< context.startX+16;x++){
            for (int z= context.startZ;z< context.startZ+16;z++){

                int snowLevel = (int) Math.floor(Math.abs(snowNoise.sample(x,0,z)*8));
                boolean plain = (context.getMask2D(x,z)&SnowdinTerrain.PLAIN)!=0;

                for (int y= context.minY;y< context.minY + context.height;y++){

                    int mask = context.getMask3D(x, y, z);

                    boolean ground = (mask & SnowdinTerrain.GROUND) != 0;
                    boolean pillar = (mask & SnowdinTerrain.PILLAR) != 0;
                    boolean ceiling = (mask & SnowdinTerrain.CEILING) != 0;
                    boolean stalactite = (mask & SnowdinTerrain.STALACTITE) != 0;

                    if (y == context.minY|| y == context.minY+ context.height-1){
                        context.setBlock(BlockMappings.BEDROCK, x,y,z);
                        continue;
                    }

                    if (plain){
                        if (mask==0){
                            if (y==PlainPoolLevel){
                                context.setBlock(BlockMappings.ICE,x,y,z);
                                //放置冰的操作实际改变了平原地形，所以要加遮罩和地面高度
                                context.addMask3D((byte) SnowdinTerrain.PLAIN,x,y,z);
                                context.setGroundHeight((short) y,x,z);
                            }else if (y<PlainPoolLevel){
                                context.setBlock(BlockMappings.WATER,x,y,z);
                                context.addMask3D((byte) SnowdinTerrain.PLAIN,x,y,z);
                            }
                            continue;
                        }
                    }

                    if (context.getGroundHeigh(x,z)==y){
                        //上方方块是实心，或者平原的湖底，就不会放置雪
                        int above = context.getMask3D(x,Math.clamp(y+1, context.minY, context.minY+ context.height-1),z);
                        if (above!=0 ||
                                (plain&&y<PlainPoolLevel)
                        ) {
                            context.setBlock(BlockMappings.FRIGID_ROCK,x,y,z);
                            continue;
                        }
                        context.setBlock(BlockMappings.SNOW_BLOCK,x,y,z);
                        if (snowLevel==0) continue;
                        if ((context.getMask2D(x,z)&SnowdinTerrain.TERRACE)!=0) continue;//不会在台地上放雪
                        context.setBlock(BLOCKS[BlockMappings.SNOW_LEVEL_1.ordinal()+snowLevel-1],x,y+1,z);

                        continue;
                    }

                    if (ground||pillar||ceiling) {
                        context.setBlock(BlockMappings.FRIGID_ROCK, x, y, z);
                        continue;
                    }

                    if (stalactite) context.setBlock(BlockMappings.PACKED_ICE,x,y,z);
                }

                if (context.getRegion(x,z)!=Regions.SNOWDIN.ordinal()){continue;}
                for (int y=context.minY;y<=ceilingMaxY/*更高的直接跳过*/;y++){
                    int aboveY = Math.clamp(y+1, context.minY, context.minY+context.height-1);
                    //天花板处理
                    if ((context.getMask3D(x,y,z)&SnowdinTerrain.CEILING)!=0){
                        double noise = smoothNoise.sample(x,y,z);

                        if (y>context.minY && context.getMask3D(x,y-1,z)==0 && noise>=-.2){
                            context.setBlock(BlockMappings.ICE,x,y,z);
                        }
                        if (context.getMask3D(x,aboveY,z)==0){
                            context.setBlock(
                                    BLOCKS
                                            [BlockMappings.SNOW_LEVEL_1.ordinal()
                                            +(int)Math.floor(Math.abs(noise)*8)
                                            ],
                                    x,aboveY,z);
                        }

                        var center = grid.sample(ICE_FEATURE_RADIUS*2 + 32, .8f, x, y, z);

                        if (possibility.sample(center.x(), center.y(), center.z()) <= .3) {
                            double radius = ICE_FEATURE_RADIUS
                                    + Math.abs(noise) * DISTURBANCE_STRENGTH;

                            if (center.distanceSquared(x, y, z) <= radius * radius) {

                                context.setBlock(BlockMappings.PACKED_ICE, x, y, z);
                            }
                        }
                    }
                }
            }
        }
    }
}
