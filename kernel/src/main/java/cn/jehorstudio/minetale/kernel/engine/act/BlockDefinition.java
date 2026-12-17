package cn.jehorstudio.minetale.kernel.engine.act;

import cn.jehorstudio.minetale.kernel.engine.actor.collision.CollisionCompile;

import java.util.List;
import java.util.function.BiFunction;

public record BlockDefinition(
        List<DataType> parameterTypes,
        DataType returnType,
        BiFunction<List<String>, List<String>, String> generator,
        BiFunction<List<String>, List<String>, String> directGenerator,
        CompileHook compileHook
) {

    @FunctionalInterface
    public interface CompileHook {
        void collect(
                CollisionCompile.Builder plan,
                String owner,
                List<String> args
        );
    }

    public BlockDefinition(
            List<DataType> parameterTypes,
            DataType returnType,
            BiFunction<List<String>, List<String>, String> generator,
            BiFunction<List<String>, List<String>, String> directGenerator
    ) {
        this(
                parameterTypes,
                returnType,
                generator,
                directGenerator,
                null
        );
    }

    public BlockDefinition(
            List<DataType> parameterTypes,
            DataType returnType,
            BiFunction<List<String>, List<String>, String> generator
    ) {
        this(
                parameterTypes,
                returnType,
                generator,
                null
        );
    }

    public BlockDefinition withCompileHook(CompileHook hook) {
        return new BlockDefinition(
                parameterTypes,
                returnType,
                generator,
                directGenerator,
                hook
        );
    }

    public static BlockDefinition instant(
            List<DataType> parameterTypes,
            BiFunction<List<String>, List<String>, String> generator
    ) {
        return new BlockDefinition(
                parameterTypes,
                null,
                (args, blocks) -> "run(() -> %s)".formatted(
                        generator.apply(args, blocks)
                ),
                generator
        );
    }

    public boolean isExpression() {
        return returnType != null;
    }
}