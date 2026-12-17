package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.misc;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.MathFunction;

public final class ToRadFunction extends MathFunction {
    private final MathValue value;

    public ToRadFunction(MathValue... values) {
        super(values);

        this.value = values[0];
    }

    @Override
    public String getName() {
        return "math.to_rad";
    }

    @Override
    public double compute(AnimationState animationState) {
        return Math.toRadians(this.value.get(animationState));
    }

    @Override
    public int getMinArgs() {
        return 1;
    }

    @Override
    public MathValue[] getArgs() {
        return new MathValue[] {this.value};
    }
}
