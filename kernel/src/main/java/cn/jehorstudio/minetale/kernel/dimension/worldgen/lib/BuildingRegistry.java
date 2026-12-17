package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

import cn.jehorstudio.minetale.kernel.LogMineTale;

public final class BuildingRegistry {
    private static volatile BuildingLibrary library;

    private BuildingRegistry() {}

    public static synchronized void initialize() {
        if (library != null) return;
        library = BuildingLibrary.load();
        LogMineTale.LOGGER.info("建筑模板初始化完毕，共 {} 个模板", library.templates().size());
    }

    public static BuildingLibrary library() {
        BuildingLibrary result = library;
        if (result == null) throw new IllegalStateException("建筑模板尚未初始化");
        return result;
    }
}
