package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;

import java.util.Set;

public record Ternary(MathValue condition, MathValue trueValue, MathValue falseValue, Set<Variable> usedVariables) implements MathValue {
    public Ternary(MathValue condition, MathValue trueValue, MathValue falseValue) {
        this(condition, trueValue, falseValue, MathValue.collectUsedVariables(condition, trueValue, falseValue));
    }

    @Override
    public double get(AnimationState animationState) {
        return this.condition.get(animationState) != 0 ? this.trueValue.get(animationState) : this.falseValue.get(animationState);
    }

    @Override
    public boolean isMutable() {
        return this.condition.isMutable() || this.trueValue.isMutable() || this.falseValue.isMutable();
    }

    @Override
    public String toString() {
        return this.condition.toString() + " ? " + this.trueValue.toString() + " : " + this.falseValue.toString();
    }
}
