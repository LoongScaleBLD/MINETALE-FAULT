package cn.jehorstudio.minetale.kernel.lib.item;

import cn.jehorstudio.minetale.kernel.lib.Obtainability;

import java.util.Objects;

/**
 * 物品原型
 * 每个实际的物品都持有一份不可变的物品原型
 * */
public final class ItemPrototype {
    public final String ID;
    public final String nameChinese;
    public final String nameEnglish;

    public final boolean stackable;

    public final int maxCount;

    public final String TEXTURE_PATH;
    public final float textureScale;
    public final boolean asBlock;//使用方块ID获取对应的模型、贴图等资源

    public final boolean unknown;

    public final Obtainability obtainability;


    ItemPrototype(Builder builder){
        this.ID=builder.ID;
        this.nameChinese=builder.nameChinese;
        this.nameEnglish=builder.nameEnglish;
        this.stackable=builder.stackable;
        this.maxCount= (this.stackable)? builder.maxCount:1;
        this.TEXTURE_PATH=builder.TEXTURE_PATH;
        this.textureScale=builder.textureScale;
        this.unknown=false;
        this.obtainability=builder.obtainability;
        this.asBlock=builder.asBlock;
    }

    /**创建一个不属于MINETALE已知的物品原型
     * <p> 两个参数最终会组合成 "NAMESPACE:ID"
     * */
    public ItemPrototype(String NAMESPACE, String ID){
        if (Objects.equals(NAMESPACE, "minetale")){
            throw new IllegalArgumentException("未知原型的命名空间不能使用 minetale");
        }

        this.ID=NAMESPACE+":"+ID;
        this.nameChinese=null;
        this.nameEnglish=null;
        this.unknown=true;

        this.stackable=false;//并不是不可堆叠，而是不知道是否可堆叠
        this.maxCount=-1;
        this.TEXTURE_PATH=null;
        this.textureScale=1;
        this.obtainability=Obtainability.INTERNAL;
        this.asBlock=false;
    }

    static class Builder{
        private final String ID;
        private final String nameChinese;
        private final String nameEnglish;
        private boolean stackable=true;
        private int maxCount=64;
        private String TEXTURE_PATH=null;
        public boolean asBlock=false;
        private float textureScale=1;
        private Obtainability obtainability=Obtainability.NORMAL;

        public Builder(String ID, String nameChinese, String nameEnglish){
            this.ID="minetale:"+ID;
            this.nameChinese=Objects.requireNonNull(nameChinese);
            this.nameEnglish=Objects.requireNonNull(nameEnglish);
            //构造器会自动为物品id添加命名空间前缀，这样在Kernel里注册物品就不必再写一遍"minetale:"
        }

        public Builder disableStackable(){
            this.stackable=false;
            return this;
        }

        public Builder setMaxCount(int count){
            if (!stackable && count!=1 ) throw new IllegalArgumentException("不可堆叠的物品却设置了非一的最大数量：" + this.ID);
            if (count > 0){
                this.maxCount=count;
                return this;
            }else {
                throw new IllegalArgumentException("使用了非正整数的最大数量：" + this.ID);
            }
        }

        public Builder useTextureAsAppearance(String TEXTURE){
            return useTextureAsAppearance(TEXTURE, 1);
        }

        public Builder useTextureAsAppearance(String TEXTURE, float scale){
            if (!Float.isFinite(scale) || scale == 0) {
                throw new IllegalArgumentException("贴图模型缩放必须是非零有限数: " + scale);
            }
            this.TEXTURE_PATH=TEXTURE;
            this.textureScale=scale;
            return this;
        }

        public Builder useBlockAsAppearance(){this.asBlock=true;return this;}

        public Builder hidden(){this.obtainability=Obtainability.HIDDEN;return this;}

        public Builder internal(){this.obtainability=Obtainability.INTERNAL;return this;}

        public ItemPrototype build(){
            return new ItemPrototype(this);
        }
    }
}
