package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

/** 矩形用地的起点和尺寸，单位为世界方块；宽度沿 X 轴，深度沿 Z 轴。 */
public record Lot(int x, int z, int width, int depth) {
}
