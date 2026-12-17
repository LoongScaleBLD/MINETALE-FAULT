package cn.jehorstudio.minetale.dimension;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.TreeRingRainbowCakeModel;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Regions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public class UndergroundSpecialEffects extends DimensionSpecialEffects {

    public UndergroundSpecialEffects(){
        super(
                Float.NaN,
                false,
                SkyType.NONE,
                false,
                true
        );
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(
            Vec3 fogColor, float brightness
    ){
        BlockPos pos = Minecraft.getInstance()
                .gameRenderer
                .getMainCamera()
                .getBlockPosition();

        //TODO：种子在以后是需要填的
        Regions region = TreeRingRainbowCakeModel.selectRegion(pos.getX(), pos.getZ(), 0L);

        fogColor= new Vec3(.3,.3,.3);

        return switch (region){
            case SNOWDIN -> new Vec3(36f/255, 41f/255, 69f/255);
            default -> fogColor;
        };
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }
}
