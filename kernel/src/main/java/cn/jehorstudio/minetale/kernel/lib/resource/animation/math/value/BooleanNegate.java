package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;

import java.util.Set;

public record BooleanNegate(MathValue value) implements MathValue {
    @Override
    public double get(AnimationState animationState) {
        return this.value.get(animationState) == 0 ? 1 : 0;
    }

    @Override
    public boolean isMutable() {
        return this.value.isMutable();
    }

    @Override
    public Set<Variable> getUsedVariables() {
        return this.value.getUsedVariables();
    }

    @Override
    public String toString() {
        return "!" + this.value.toString();
    }
}
