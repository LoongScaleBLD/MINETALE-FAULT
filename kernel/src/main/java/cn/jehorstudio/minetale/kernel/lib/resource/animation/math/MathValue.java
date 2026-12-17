package cn.jehorstudio.minetale.kernel.lib.resource.animation.math;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value.Variable;

import java.util.Set;
import java.util.function.ToDoubleFunction;

public interface MathValue extends ToDoubleFunction<AnimationState> {

    double get(AnimationState animationState);

    default boolean isMutable() {
        return true;
    }

    default Set<Variable> getUsedVariables() {
        return Set.of();
    }

    public static Set<Variable> collectUsedVariables(MathValue... values) {
        if (values.length == 0)
            return Set.of();

        if (values.length == 1)
            return values[0].getUsedVariables();

        Set<Variable> usedVariables = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        for (MathValue value : values) {
            usedVariables.addAll(value.getUsedVariables());
        }

        return usedVariables;
    }

    @Override
    default double applyAsDouble(AnimationState animationState) {
        return get(animationState);
    }
}
