package cn.jehorstudio.minetale.kernel.lib.save;

public enum DataSlot {
    MAIN("minetale"),
    PLAYER("minetale_player"),
    PROXY_ENTITY("minetale_proxy_entity")
    ;

    private final String fileName;

    DataSlot(String fileName){
        this.fileName=fileName;
    }

    public String fileName(){return fileName;}
}
