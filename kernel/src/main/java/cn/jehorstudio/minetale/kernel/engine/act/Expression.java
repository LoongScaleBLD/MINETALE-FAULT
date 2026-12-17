package cn.jehorstudio.minetale.kernel.engine.act;

/** type 为 null 表示由 Java 编译器确定类型 */
public record Expression(
        DataType type,
        String code
) {
}
