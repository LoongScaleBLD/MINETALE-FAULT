package cn.jehorstudio.minetale.kernel.sync;

/**Kernel内部的两端互通数据定义*/
public record DataKey<Q, R>(String id, Class<Q> queryType, Class<R> resultType) {}
