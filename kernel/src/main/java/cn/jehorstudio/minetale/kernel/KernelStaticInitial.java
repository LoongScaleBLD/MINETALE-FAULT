package cn.jehorstudio.minetale.kernel;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.BuildingRegistry;

import cn.jehorstudio.minetale.kernel.lib.block.BlockRegistry;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import cn.jehorstudio.minetale.kernel.lib.resource.Translation;

public final class KernelStaticInitial {
    private KernelStaticInitial(){}
    private static boolean initialized = false;

    public static synchronized void initialize(){
        if (initialized) return;

        BlockRegistry.registerAll();
        //方块必须先于物品注册，因为物品需要批量给方块注册成方块物品

        ItemRegistry.registerAll();
        registerStaticTranslation();
        BuildingRegistry.initialize();

        initialized = true;

        LogMineTale.LOGGER.info("Kernel静态初始化完毕");
    }

    private static synchronized void registerStaticTranslation(){
        Translation.register(
                "itemGroup.minetale.main",
                "地底传说: 错构",
                "MINETALE: FAULT"
        );

        Translation.register("commands.minetale.internal_block",
                "不希望你获取这个方块...", "don't want u get this...");

        Translation.register(
                "commands.minetale.internal_item",
                "不希望你获取这个物品...",
                "don't want u get this..."
        );
    }
}
