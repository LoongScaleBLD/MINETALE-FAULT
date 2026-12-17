package cn.jehorstudio.minetale.kernel.lib.resource;

public interface Model {

    String getModelID();

    /**
     * Geckolib 对自己的模型资源路径有要求，所以这里只提供模型id，让Implementation通过对应版本的Geckolib API获取资源路径。
     * <p>
     * Kernel 提供的原始Geckolib资源这样组织：
     * <p> "assets\model\geckolib\"是根目录，每组模型资源包括几何、动画、贴图，放在同一个与资源id同名（不含命名空间）的文件夹中
     * */
    enum Geckolib implements Model {
        SOUL("soul"),
        SANS("sans"),
        UNDYNE("undyne"),
        UNDYNE_THE_UNDYING("undyne_the_undying"),
        FLOWEY("flowey"),
        GASTER_BLASTER("gaster_blaster")
        ;

        private final String modelID;

        Geckolib(String modelID){
            this.modelID="minetale:"+modelID;
        }

        public String getModelID(){return modelID;}
    }

    /** OBJ 原始资源按 assets/model/obj/{模型路径}/{文件名} 组织，模型与贴图放在同一目录。 */
    enum ObjModel implements Model {
        SOUL("soul");

        private final String modelID;

        ObjModel(String modelID){
            this.modelID="minetale:"+modelID;
        }

        @Override
        public String getModelID(){return modelID;}
    }

    /**
     * glTF 原始资源按 assets/model/gltf/{模型路径}/{文件名} 组织。
     * <p>
     */
    enum GltfModel implements Model {
        ;

        private final String modelID;

        GltfModel(String modelID){
            this.modelID="minetale:"+modelID;
        }

        @Override
        public String getModelID(){return modelID;}
    }
}
