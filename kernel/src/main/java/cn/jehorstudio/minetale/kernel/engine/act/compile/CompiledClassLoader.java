package cn.jehorstudio.minetale.kernel.engine.act.compile;

import java.util.Map;

public final class CompiledClassLoader extends ClassLoader {

    private final Map<String, byte[]> classes;

    public CompiledClassLoader(Map<String, byte[]> classes){
        super(CompiledClassLoader.class.getClassLoader());
        this.classes=Map.copyOf(classes);
    }

    @Override
    protected Class<?> findClass(String name)
            throws ClassNotFoundException{

        byte[] bytes = classes.get(name);

        if (bytes==null){
            throw new ClassNotFoundException(name);
        }

        return defineClass(
                name,
                bytes,
                0,
                bytes.length
        );
    }
}