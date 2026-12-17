package cn.jehorstudio.minetale.kernel.contract;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 声明跨端事件，接收端由 {@link EventContract} 指定。 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface CrossSide {
    /** 稳定的传输 ID，原样使用，格式为 [a-z0-9_.-]+(:[a-z0-9_./-]+)?。 */
    String value();
}
