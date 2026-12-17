package cn.jehorstudio.minetale.kernel.engine.act;

import cn.jehorstudio.minetale.kernel.engine.act.translation.Vectors.Vec3;

public enum DataType {
    INT("int", int.class, "0"),
    DOUBLE("double", double.class, "0.0"),
    BOOLEAN("boolean", boolean.class, "false"),
    STRING("string", String.class, "\"\""),
    VEC3("vec3", Vec3.class, Vec3.class.getCanonicalName()+".ZERO")
    ;

    private final String name;
    public String typeName(){return name;}

    private final Class<?> javaType;
    public Class<?> javaType(){return javaType;}

    private final String defaultValue;
    public String defaultValue(){return defaultValue;}

    DataType(
            String name,
            Class<?> javaType,
            String defaultValue
    ){
        this.name=name;
        this.javaType=javaType;
        this.defaultValue=defaultValue;
    }

    public static DataType fromName(String name){
        for (var type: values()){
            if (type.typeName().equals(name)){
                return type;
            }
        }

        throw new IllegalArgumentException("未知的数据类型"+name);
    }
}
