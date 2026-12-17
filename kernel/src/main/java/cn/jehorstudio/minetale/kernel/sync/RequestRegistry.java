package cn.jehorstudio.minetale.kernel.sync;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

public final class RequestRegistry {
    private final Map<String, Entry<?, ?>> entries = new HashMap<>();

    public <Q, R> void register(DataKey<Q, R> key, Function<Q, R> getter) {
        if  (entries.putIfAbsent(key.id(), new Entry<>(key, getter)) != null){
            throw new IllegalArgumentException("重复注册: " + key.id());
        }
    }

    /** Implementation 按收到的 ID 查找定义；未注册时为 null */
    public Entry<?, ?> get(String id) {
        return entries.get(id);
    }

    public record Entry<Q, R>(DataKey<Q, R> key, Function<Q, R> getter) {
        public R get(Q query) {
            return getter.apply(query);
        }
    }
}
