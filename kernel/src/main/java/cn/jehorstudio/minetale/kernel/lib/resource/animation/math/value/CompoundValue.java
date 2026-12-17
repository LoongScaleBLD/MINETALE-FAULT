package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.value;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;

import java.util.Set;
import java.util.StringJoiner;

public record CompoundValue(MathValue[] subValues, Set<Variable> usedVariables) implements MathValue {
    public CompoundValue(MathValue[] subValues) {
        this(subValues, MathValue.collectUsedVariables(subValues));
    }

    @Override
    public double get(AnimationState animationState) {
        for (int i = 0; i < this.subValues.length - 1; i++) {
            this.subValues[i].get(animationState);
        }

        return this.subValues[this.subValues.length - 1].get(animationState);
    }

    @Override
    public String toString() {
        final StringJoiner joiner = new StringJoiner("; ");

        for (MathValue subValue : this.subValues) {
            joiner.add(subValue.toString());
        }

        return joiner.toString();
    }
}
