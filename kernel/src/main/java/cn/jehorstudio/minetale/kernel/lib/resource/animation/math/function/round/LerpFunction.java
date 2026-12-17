package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.round;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.MathFunction;

public final class LerpFunction extends MathFunction {
    private final MathValue min;
    private final MathValue max;
    private final MathValue delta;

    public LerpFunction(MathValue... values) {
        super(values);

        this.min = values[0];
        this.max = values[1];
        this.delta = values[2];
    }

    @Override
    public String getName() {
        return "math.lerp";
    }

    @Override
    public double compute(AnimationState animationState) {
        return AnimationState.lerp(this.delta.get(animationState), this.min.get(animationState), this.max.get(animationState));
    }

    @Override
    public int getMinArgs() {
        return 3;
    }

    @Override
    public MathValue[] getArgs() {
        return new MathValue[] {this.min, this.max, this.delta};
    }
}
