package cn.jehorstudio.minetale.kernel.runtime;

public enum RuntimeSide{
    CLIENT,
    SERVER,
    INTEGRATED;

    public boolean accepts(java.util.Set<RuntimeSide> sides) {
        return sides.contains(this) || this == INTEGRATED && sides.contains(SERVER);
    }
}
