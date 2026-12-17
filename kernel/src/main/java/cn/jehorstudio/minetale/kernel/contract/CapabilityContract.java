package cn.jehorstudio.minetale.kernel.contract;

import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Repeatable(CapabilityContract.List.class)
public @interface CapabilityContract {
    RuntimeSide side();
    Requirement requirement();

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    @interface List {
        CapabilityContract[] value();
    }
}
