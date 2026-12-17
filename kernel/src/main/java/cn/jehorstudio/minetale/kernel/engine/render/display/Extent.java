package cn.jehorstudio.minetale.kernel.engine.render.display;

public record Extent(int width, int height) {
    public Extent {
        if (width < 0 || height < 0) throw new IllegalArgumentException("窗口尺寸不能为负");
    }
    public boolean empty() { return width == 0 || height == 0; }
}
