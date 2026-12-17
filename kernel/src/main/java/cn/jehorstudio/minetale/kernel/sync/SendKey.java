package cn.jehorstudio.minetale.kernel.sync;

public record SendKey<E>(
        String id,
        Class<E> eventType
) {
}
