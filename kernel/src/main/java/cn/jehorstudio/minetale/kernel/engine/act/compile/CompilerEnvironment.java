package cn.jehorstudio.minetale.kernel.engine.act.compile;

import org.eclipse.jdt.core.compiler.CharOperation;
import org.eclipse.jdt.internal.compiler.classfmt.ClassFileReader;
import org.eclipse.jdt.internal.compiler.classfmt.ClassFormatException;
import org.eclipse.jdt.internal.compiler.env.ICompilationUnit;
import org.eclipse.jdt.internal.compiler.env.INameEnvironment;
import org.eclipse.jdt.internal.compiler.env.NameEnvironmentAnswer;

import java.io.IOException;
import java.util.Map;

final class CompilerEnvironment implements INameEnvironment {

    private final ClassLoader loader;
    private final Map<String, ICompilationUnit> sources;

    CompilerEnvironment(
            ClassLoader loader,
            Map<String, ICompilationUnit> sources
    ){
        this.loader=loader;
        this.sources=sources;
    }

    @Override
    public NameEnvironmentAnswer findType(char[][] compoundTypeName){
        return findType(new String(
                CharOperation.concatWith(compoundTypeName, '.')
        ));
    }

    @Override
    public NameEnvironmentAnswer findType(
            char[] typeName,
            char[][] packageName
    ){
        return findType(
                qualify(packageName, typeName)
        );
    }

    private NameEnvironmentAnswer findType(String name){
        var source = sources.get(name);

        if (source!=null){
            return new NameEnvironmentAnswer(source, null);
        }

        String path = name.replace('.', '/')+".class";

        try(var stream = loader.getResourceAsStream(path)){
            if (stream==null) return null;

            var reader = new ClassFileReader(
                    stream.readAllBytes(),
                    path.toCharArray(),
                    true
            );

            return new NameEnvironmentAnswer(reader, null);
        } catch (IOException | ClassFormatException error){
            throw new IllegalStateException(
                    "无法读取类: "+name, error
            );
        }
    }

    @Override
    public boolean isPackage(
            char[][] parentPackageName,
            char[] packageName
    ){
        String name = qualify(parentPackageName, packageName);

        return !sources.containsKey(name)
                && loader.getResource(
                name.replace('.', '/')+".class"
        )==null;
    }

    private static String qualify(char[][] parent, char[] name){
        if (parent==null || parent.length==0){
            return new String(name);
        }

        return new String(
                CharOperation.concatWith(parent, '.')
        )+"."+new String(name);
    }

    @Override
    public void cleanup(){}
}