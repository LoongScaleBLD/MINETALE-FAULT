package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.BlockMappings;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.WorldgenBlockAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;

public class WorldgenBlockAccessImplementation implements WorldgenBlockAccess {
    private final WorldGenLevel level;

    public WorldgenBlockAccessImplementation(WorldGenLevel level){
        this.level = level;
    }

    @Override
    public BlockMappings read(int x, int y, int z) {
        BlockState state = level.getBlockState(new BlockPos(x,y,z));
        return BlockMapping.reverseMapping.get(state);
    }

    @Override
    public boolean write(BlockMappings block, int x, int y, int z) {
        BlockState state = BlockMapping.mapping.get(block);

        return level.setBlock(new BlockPos(x,y,z),state,2);
    }
}
