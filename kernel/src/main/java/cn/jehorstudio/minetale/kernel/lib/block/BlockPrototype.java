package cn.jehorstudio.minetale.kernel.lib.block;

import cn.jehorstudio.minetale.kernel.lib.Obtainability;

import java.util.Objects;

public class BlockPrototype {
    public final String ID;
    public final String nameChinese;
    public final String nameEnglish;

    public final boolean stackable;

    public final int maxCount;

    public final boolean common;

    /** 乱序：使用随机旋转、镜像的方块外观。 */
    public final boolean scrambled;

    /** 使用透明裁剪渲染。 */
    public final boolean cutout;

    public final boolean unknown;

    public final Obtainability obtainability;

    public int lightLevel;

    BlockPrototype(Builder builder){
        this.ID=builder.ID;
        this.nameChinese=builder.nameChinese;
        this.nameEnglish=builder.nameEnglish;
        this.stackable=builder.stackable;
        this.maxCount=(this.stackable)? builder.maxCount:1;
        this.common=builder.common;
        this.scrambled=builder.scrambled;
        this.cutout=builder.cutout;
        this.unknown=false;
        this.obtainability=builder.obtainability;
        this.lightLevel=builder.lightLevel;
    }

    /**创建一个不属于MINETALE已知的物品原型
     * <p> 两个参数最终会组合成 "NAMESPACE:ID"
     * */
    public BlockPrototype(String NAMESPACE, String ID){
        if (Objects.equals(NAMESPACE, "minetale")){
            throw new IllegalArgumentException("未知原型的命名空间不能为 minetale");
        }

        this.ID=NAMESPACE+":"+ID;
        this.nameChinese=null;
        this.nameEnglish=null;
        this.unknown=true;

        this.stackable=false;//并非不可堆叠，而是不知道能否堆叠
        this.maxCount=-1;
        this.common=false;
        this.scrambled=false;
        this.cutout=false;
        this.obtainability=Obtainability.INTERNAL;

        this.lightLevel=0;
    }

    static class Builder{
        private final String ID;
        private final String nameChinese;
        private final String nameEnglish;
        private boolean stackable = true;
        private int maxCount = 64;
        private boolean common=true;
        private boolean scrambled=false;
        private boolean cutout=false;
        private Obtainability obtainability=Obtainability.NORMAL;
        private int lightLevel=0;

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

        public Builder scramble(){
            this.scrambled=true;
            return this;
        }

        public Builder unCommon(){
            this.common=false;
            return this;
        }

        public Builder glow(int level){
            this.lightLevel=Math.clamp(level,0,15);
            return this;
        }

        public Builder cutout(){
            this.cutout=true;
            return this;
        }

        public Builder hidden(){this.obtainability=Obtainability.HIDDEN;return this;}

        public Builder internal(){this.obtainability=Obtainability.INTERNAL;return this;}

        public BlockPrototype build(){
            return new BlockPrototype(this);
        }
    }
}
