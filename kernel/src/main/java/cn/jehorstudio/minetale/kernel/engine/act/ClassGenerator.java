package cn.jehorstudio.minetale.kernel.engine.act;

import java.util.Collection;
import java.util.StringJoiner;

public final class ClassGenerator {

    private static final String PACKAGE=
            "cn.jehorstudio.minetale.kernel.engine.generated";

    public static JavaSource generate(
            String className,
            Class<?> parent,
            Collection<String> imports,
            String body
    ) {
        return generate(
                className,
                parent,
                imports,
                body,
                generateConstructors(className, parent)
        );
    }

    public static JavaSource generate(
            String className,
            Class<?> parent,
            Collection<String> imports,
            String body,
            String constructors
    ) {
        String source = """
            package %s;

            %s

            public final class %s extends %s {
            %s
            %s
            }
            """.formatted(
                PACKAGE,
                String.join("\n", imports),
                className,
                parent.getCanonicalName(),
                constructors.indent(4).stripTrailing(),
                body.indent(4).stripTrailing()
        );

        return new JavaSource(
                PACKAGE + "." + className,
                source
        );
    }

    private static String generateConstructors(
            String className,
            Class<?> parent
    ){
        StringBuilder result = new StringBuilder();

        for (var constructor: parent.getConstructors()){
            var types = constructor.getParameterTypes();

            StringJoiner parameters = new StringJoiner(", ");
            StringJoiner arguments = new StringJoiner(", ");

            for (int i=0;i<types.length;i++){
                String name = "arg"+i;

                parameters.add(types[i].getCanonicalName()+" "+name);
                arguments.add(name);
            }

            result.append("""
                public %s(%s){
                    super(%s);
                }

                """.formatted(
                    className,
                    parameters,
                    arguments
            ));
        }

        return result.toString();
    }
}