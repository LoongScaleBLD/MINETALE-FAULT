package cn.jehorstudio.minetale.kernel.lib.item;

import cn.jehorstudio.minetale.kernel.LogMineTale;
import cn.jehorstudio.minetale.kernel.lib.Obtainability;
import cn.jehorstudio.minetale.kernel.lib.block.BlockPrototype;
import cn.jehorstudio.minetale.kernel.lib.block.BlockRegistry;
import cn.jehorstudio.minetale.kernel.lib.resource.Sprite;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kernel内部的简易物品注册 <p>
 * 从 ItemPrototype 类实例化来注册一个Kernel中有的物品 <p>
 * 之后的具体某个物品则从这里复制一份实例数据 <p>
 * 运行时中实例化的物品视为非法物品
 * */
public class ItemRegistry {
    private static final HashMap<String, ItemPrototype> registryMap = new HashMap<>();

    public static final ItemPrototype SOUL = new ItemPrototype(
            new ItemPrototype.Builder("soul", "§l§4 灵魂", "§l§4 SOUL")
                    .disableStackable()
                    .useTextureAsAppearance(Sprite.sprite.SOUL,0.7f)
                    .internal()
    );

    public static void registerAll(){
        registerItem(SOUL);

        for (BlockPrototype prototype: BlockRegistry.all()){
            registerBlockItem(prototype);
        }//批量注册方块物品

        LogMineTale.LOGGER.info("Kernel内部物品原型全部注册完毕");
    }

    public static void registerItem(ItemPrototype itemPrototype){
        if (itemPrototype.unknown){
            throw new IllegalArgumentException("不能注册未知物品原型");
        }
        registryMap.putIfAbsent(itemPrototype.ID, itemPrototype);
    }

    public static void registerBlockItem(BlockPrototype blockPrototype){
        if (blockPrototype.unknown){
            throw new IllegalArgumentException("不能注册未知方块作为方块物品");
        }
        var builder = new ItemPrototype.Builder(blockPrototype.ID.substring("minetale:".length()), blockPrototype.nameChinese, blockPrototype.nameEnglish)
                .setMaxCount(blockPrototype.maxCount).useBlockAsAppearance();

        if (!blockPrototype.stackable){
            builder.disableStackable();
        }

        if (blockPrototype.obtainability== Obtainability.HIDDEN){
            builder.hidden();
        }

        if (blockPrototype.obtainability== Obtainability.INTERNAL){
            builder.internal();
        }

        ItemPrototype itemBlockPrototype = builder.build();

        registryMap.putIfAbsent(blockPrototype.ID, itemBlockPrototype);
    }

    public static boolean inquireIfExists(ItemPrototype prototype){
        return registryMap.get(prototype.ID) == prototype;
    }

    public static ItemPrototype getByID(String id) {
        return registryMap.get(id);
    }

    public static Collection<ItemPrototype> all(){return List.copyOf(registryMap.values());
    }
}
