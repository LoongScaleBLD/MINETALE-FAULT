package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.generic;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.MathFunction;

public final class SinFunction extends MathFunction {
    private final MathValue value;

    public SinFunction(MathValue... values) {
        super(values);

        this.value = values[0];
    }

    @Override
    public String getName() {
        return "math.sin";
    }

    @Override
    public double compute(AnimationState animationState) {
        return Math.sin(this.value.get(animationState) * (Math.PI / 180));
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
