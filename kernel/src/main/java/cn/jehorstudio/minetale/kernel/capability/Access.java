package cn.jehorstudio.minetale.kernel.capability;

import cn.jehorstudio.minetale.kernel.KernelRuntime;

public final class Access {
    private Access(){};

    public static <T> T get(Class<T> type){
        return KernelRuntime.current()
                .bindings()
                .capability(type);
    }
}
