package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;

import java.util.Set;

public record Group(MathValue contents) implements MathValue {
    @Override
    public double get(AnimationState animationState) {
        return this.contents.get(animationState);
    }

    @Override
    public boolean isMutable() {
        return this.contents.isMutable();
    }

    @Override
    public Set<Variable> getUsedVariables() {
        return this.contents.getUsedVariables();
    }

    @Override
    public String toString() {
        return "(" + this.contents.toString() + ")";
    }
}
