package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.BlockMappings;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public class BlockMapping {
    public static final EnumMap<BlockMappings, BlockState> mapping = new EnumMap<>(BlockMappings.class);
    public static final Map<BlockState, BlockMappings> reverseMapping = new HashMap<>();

    static {
        mapping.put(BlockMappings.AIR, Blocks.AIR.defaultBlockState());
        mapping.put(BlockMappings.BEDROCK, Blocks.BEDROCK.defaultBlockState());
        mapping.put(BlockMappings.STONE, Blocks.STONE.defaultBlockState());
        mapping.put(BlockMappings.ANDESITE, Blocks.ANDESITE.defaultBlockState());
        mapping.put(BlockMappings.FRIGID_ROCK, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(MineTale.modid,"frigid_rock")).defaultBlockState());

        mapping.put(BlockMappings.SPRUCE_LOG, Blocks.SPRUCE_LOG.defaultBlockState());
        mapping.put(BlockMappings.SNOWDIN_SPRUCE_LEAVE, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(MineTale.modid,"snowdin_spruce_leave")).defaultBlockState());

        mapping.put(BlockMappings.SNOW_BLOCK, Blocks.SNOW_BLOCK.defaultBlockState());
        for (int i=1;i<=7;i++){//只注册7个，Level8等同于雪块
            BlockMappings block = BlockMappings.values()[
                        BlockMappings.SNOW_LEVEL_1.ordinal() + i -1
                    ];
            mapping.put(block, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, i));
        }

        mapping.put(BlockMappings.WATER, Blocks.WATER.defaultBlockState());
        mapping.put(BlockMappings.ICE, Blocks.ICE.defaultBlockState());
        mapping.put(BlockMappings.PACKED_ICE, Blocks.PACKED_ICE.defaultBlockState());
        mapping.put(BlockMappings.BLUE_ICE, Blocks.BLUE_ICE.defaultBlockState());

        //生成反向映射
        mapping.forEach((material, state)->reverseMapping.put(state,material));
    }

    private BlockMapping(){}
}
