package cn.jehorstudio.minetale.kernel.lib.block;

import cn.jehorstudio.minetale.kernel.LogMineTale;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;

public class BlockRegistry {
    private static final HashMap<String, BlockPrototype> registryMap = new HashMap<>();

    public static final BlockPrototype FRIGID_ROCK = new BlockPrototype(
            new BlockPrototype.Builder("frigid_rock", "冷岩", "frigid rock"));
    public static final BlockPrototype GEO_ROCK = new BlockPrototype(
            new BlockPrototype.Builder("geo_rock", "地岩", "geo rock").scramble());

    public static final BlockPrototype SNOWDIN_SPRUCE_LEAVE = new BlockPrototype(
            new BlockPrototype.Builder("snowdin_spruce_leave", "雪町云杉叶", "snowdin spruce leave").cutout());

    public static void registerAll(){
        registerBlock(GEO_ROCK);
        registerBlock(FRIGID_ROCK);
        registerBlock(SNOWDIN_SPRUCE_LEAVE);

        LogMineTale.LOGGER.info("Kernel内部方块原型全部注册完毕");
    }

    public static void registerBlock(BlockPrototype blockPrototype){
        if (blockPrototype.unknown){
            throw new IllegalArgumentException("不能注册未知方块原型");
        }
        registryMap.putIfAbsent(blockPrototype.ID, blockPrototype);
    }

    public static boolean inquireIfExists(BlockPrototype prototype){
        return registryMap.get(prototype.ID) == prototype;
    }

    public static BlockPrototype getByID(String id){return registryMap.get(id);}

    public static Collection<BlockPrototype> all(){return List.copyOf(registryMap.values());
    }
}
