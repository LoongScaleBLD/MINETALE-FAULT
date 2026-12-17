package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.Operator;

import java.util.Set;

public record Calculation(Operator operator, MathValue argA, MathValue argB, boolean isMutable, Set<Variable> usedVariables, java.util.concurrent.atomic.AtomicReference<Double> cachedValue) implements MathValue {
    public Calculation(Operator operator, MathValue argA, MathValue argB) {
        this(operator, argA, argB, argA.isMutable() || argB.isMutable(), MathValue.collectUsedVariables(argA, argB), new java.util.concurrent.atomic.AtomicReference<Double>(Double.MIN_VALUE));
    }

    @Override
    public double get(AnimationState animationState) {
        if (this.isMutable)
            return this.operator.compute(this.argA.get(animationState), this.argB.get(animationState));

        if (this.cachedValue.get() == Double.MIN_VALUE)
            this.cachedValue.set(this.operator.compute(this.argA.get(animationState), this.argB.get(animationState)));

        return this.cachedValue.get();
    }

    @Override
    public Set<Variable> getUsedVariables() {
        return this.usedVariables;
    }

    @Override
    public String toString() {
        return this.argA.toString() + " " + this.operator.symbol() + " " + this.argB.toString();
    }
}
