package cn.jehorstudio.minetale.kernel.dimension;

import java.util.UUID;

/**
 * 由DimensionManager所管理的每个具体的地底世界数据，每个（组）玩家拿到的就是这个类的实例。
 * */
public record DimensionProfile(
        UUID profileID
) {
}
