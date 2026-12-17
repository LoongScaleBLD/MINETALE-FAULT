package cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.random;

import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.AnimationState;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.MathValue;
import cn.jehorstudio.minetale.kernel.lib.resource.animation.math.function.MathFunction;

import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public final class RandomIntegerFunction extends MathFunction {
    private final MathValue valueA;
    private final MathValue valueB;
    private final MathValue seed;
    private final Random random;

    public RandomIntegerFunction(MathValue... values) {
        super(values);

        this.valueA = values[0];
        this.valueB = values.length >= 2 ? values[1] : null;
        this.seed = values.length >= 3 ? values[2] : null;
        this.random = this.seed != null ? new Random() : null;
    }

    @Override
    public String getName() {
        return "math.random_integer";
    }

    @Override
    public double compute(AnimationState animationState) {
        int result;
        int valueA = (int)Math.round(this.valueA.get(animationState));
        Random random;

        if (this.random != null) {
            this.random.setSeed((long)this.seed.get(animationState));
            random = this.random;
        }
        else {
            random = ThreadLocalRandom.current();
        }

        if (this.valueB != null) {
            int valueB = (int)Math.round(this.valueB.get(animationState));
            int min = Math.min(valueA, valueB);
            int max = Math.max(valueA, valueB);

            result = min + random.nextInt(max + 1 - min);
        }
        else {
            result = random.nextInt(0, valueA + 1);
        }

        return result;
    }

    @Override
    public boolean isMutable(MathValue... values) {
        if (values.length < 3)
            return true;

        return super.isMutable(values);
    }

    @Override
    public int getMinArgs() {
        return 1;
    }

    @Override
    public MathValue[] getArgs() {
        if (this.seed != null)
            return new MathValue[] {this.valueA, this.valueB, this.seed};

        if (this.valueB != null)
            return new MathValue[] {this.valueA, this.valueB};

        return new MathValue[] {this.valueA};
    }
}
