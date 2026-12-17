package cn.jehorstudio.minetale.kernel.sync;

import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 当前 Kernel 编译单元中所有跨端事件的只读目录，数据由注解处理器生成。 */
public final class CrossSideEvents {
    public record Entry<E>(SendKey<E> key, Set<RuntimeSide> receivers) {
        public Entry {
            Objects.requireNonNull(key);
            receivers = Set.copyOf(receivers);
            if (receivers.isEmpty()) throw new IllegalArgumentException("缺少接收端");
        }

        public String id() { return key.id(); }
        public Class<E> type() { return key.eventType(); }
    }

    private static final Map<String, Entry<?>> BY_ID;
    private static final Map<Class<?>, Entry<?>> BY_TYPE;

    static {
        Map<String, Entry<?>> ids = new LinkedHashMap<>();
        Map<Class<?>, Entry<?>> types = new LinkedHashMap<>();
        for (Entry<?> entry : GeneratedCrossSideEvents.entries()) {
            if (ids.putIfAbsent(entry.id(), entry) != null || types.putIfAbsent(entry.type(), entry) != null) {
                throw new IllegalStateException("重复跨端事件：" + entry.id());
            }
        }
        BY_ID = Map.copyOf(ids);
        BY_TYPE = Map.copyOf(types);
    }

    private CrossSideEvents() {}

    public static Collection<Entry<?>> all() { return BY_ID.values(); }

    /** 未知 ID 抛出异常，接收方拒绝目录外的网络事件。 */
    public static Entry<?> byId(String id) {
        Entry<?> entry = BY_ID.get(Objects.requireNonNull(id));
        if (entry == null) throw new IllegalArgumentException("未知跨端事件ID: " + id);
        return entry;
    }

    @SuppressWarnings("unchecked")
    public static <E> Entry<E> byType(Class<E> type) {
        Entry<?> entry = BY_TYPE.get(Objects.requireNonNull(type));
        if (entry == null) throw new IllegalArgumentException("未知跨端事件类型：" + type.getName());
        return (Entry<E>) entry;
    }

    public static Set<Class<?>> receivableOn(RuntimeSide side) {
        Objects.requireNonNull(side);
        return BY_TYPE.values().stream().filter(entry -> side.accepts(entry.receivers()))
                .map(Entry::type).collect(Collectors.toUnmodifiableSet());
    }

    @SuppressWarnings("unchecked")
    public static <E> SendKey<E> keyFor(E event, RuntimeSide receiver) {
        Objects.requireNonNull(event);
        Objects.requireNonNull(receiver);
        Entry<E> entry = byType((Class<E>) event.getClass());
        if (!receiver.accepts(entry.receivers())) {
            throw new IllegalArgumentException("跨端事件(" + entry.id() + ")不能在" + receiver + "上接收");
        }
        return entry.key();
    }
}
