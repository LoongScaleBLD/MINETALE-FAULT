package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.ToDoubleFunction;

public record Variable(String name, AtomicReference<ToDoubleFunction<AnimationState>> value) implements MathValue {
    public Variable(String name, double value) {
        this(name, animationState -> value);
    }

    public Variable(String name, ToDoubleFunction<AnimationState> value) {
        this(name, new AtomicReference<>(value));
    }

    @Override
    public double get(AnimationState animationState) {
        return animationState != null && animationState.variables().containsKey(name)
                ? animationState.variables().get(name) : value.get().applyAsDouble(animationState);
    }

    public void set(final double value) {
        this.value.set(animationState -> value);
    }

    public void set(final ToDoubleFunction<AnimationState> value) {
        this.value.set(value);
    }

    @Override
    public Set<Variable> getUsedVariables() {
        return Set.of(this);
    }

    @Override
    public String toString() {
        return "variable(" + this.name + ")";
    }
}
