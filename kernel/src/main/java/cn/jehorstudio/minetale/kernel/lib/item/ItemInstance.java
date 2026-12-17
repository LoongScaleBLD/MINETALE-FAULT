package cn.jehorstudio.minetale.kernel.lib.item;

import java.util.UUID;

/**
 * 在 Kernel 内部表示一个实际的物品
 * */
public class ItemInstance {
    private final ItemPrototype type;
    private final UUID uuid;
    private int count;

    public ItemInstance(ItemPrototype type){
        if (!type.unknown && !ItemRegistry.inquireIfExists(type)){
            throw new IllegalArgumentException("物品原型未注册");
        }
        this.type=type;
        this.uuid=UUID.randomUUID();
        this.count=1;
    }

    public ItemInstance(ItemPrototype type, int count){
        this(type);
        if (type.unknown){
            //未知数量上限
            if (count < 1) {
                throw new IllegalArgumentException("非法数量");
            }
            this.count = count;
        }else {
            if (!type.stackable) return;
            if (count>=1&&count<=type.maxCount) this.count=count;
            else if (count>type.maxCount) this.count=type.maxCount;
            else throw new IllegalArgumentException("非法数量");
        }
    }

    public UUID uuid(){return uuid;}

    public ItemPrototype prototype(){return type;}

    public int getCount(){return count;}
}
