package cn.jehorstudio.minetale.kernel.runtime;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContractIndex;
import cn.jehorstudio.minetale.kernel.contract.EventContractIndex;

import cn.jehorstudio.minetale.kernel.contract.Requirement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record ImplementationBindings(
        Set<Class<?>> events,
        Map<Class<?>, Object> capabilities) {

    public ImplementationBindings {
        events = Set.copyOf(events);
        capabilities = Map.copyOf(capabilities);
        for (var entry : capabilities.entrySet()) {
            if (!entry.getKey().isInterface() || !entry.getKey().isInstance(entry.getValue())) {
                throw new IllegalArgumentException("能力实现与接口不匹配：" + entry.getKey().getName());
            }
        }
    }

    public ImplementationBindings(Set<Class<?>> events) {
        this(events, Map.of());
    }

    public <T> T capability(Class<T> type) {
        return type.cast(capabilities.get(type));
    }

    public void validate(RuntimeSide side) {
        Objects.requireNonNull(side);
        var missing = new ArrayList<String>();
        validateTable(side, events, EventContractIndex.EVENTS, "事件", missing);
        validateTable(side, capabilities.keySet(), CapabilityContractIndex.CAPABILITIES, "能力", missing);
        if (!missing.isEmpty()) {
            throw new IllegalStateException("缺少必需实现：" + String.join(", ", missing));
        }
    }

    private static void validateTable(RuntimeSide side, Set<Class<?>> bindings,
                                      Map<Class<?>, Map<RuntimeSide, Requirement>> index,
                                      String kind, List<String> missing) {
        for (var type : bindings) {
            if (!index.containsKey(type)) {
                throw new IllegalArgumentException(kind + "不在目录中：" + type.getName());
            }
        }
        for (var entry : index.entrySet()) {
            var type = entry.getKey();
            var requirement = entry.getValue().getOrDefault(side, side == RuntimeSide.INTEGRATED ? entry.getValue().get(RuntimeSide.SERVER) : null);
            if (bindings.contains(type)) {
                if (requirement == null) {
                    throw new IllegalArgumentException(kind + "不适用于当前端：" + type.getName() + " " + side);
                }
                continue;
            }
            if (requirement == null) continue;
            String message = kind + " " + side + " " + type.getName() + " " + requirement;
            if (requirement == Requirement.REQUIRE) missing.add(message);
            if (requirement == Requirement.RECOMMEND) {
                System.getLogger(ImplementationBindings.class.getName()).log(System.Logger.Level.WARNING,
                        "缺少推荐" + kind + "实现：" + message);
            }
        }
    }
}
