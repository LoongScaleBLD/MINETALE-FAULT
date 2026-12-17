package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;

import java.util.Set;

public record VariableAssignment(Variable variable, MathValue value) implements MathValue {
    @Override
    public double get(AnimationState animationState) {
        animationState.variables().put(variable.name(), value.get(animationState));

        return 0;
    }

    @Override
    public Set<Variable> getUsedVariables() {
        return this.value.getUsedVariables();
    }

    @Override
    public String toString() {
        return this.variable.name() + "=" + this.value.toString();
    }
}
