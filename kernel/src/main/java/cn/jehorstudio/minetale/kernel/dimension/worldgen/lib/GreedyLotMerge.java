package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 每轮合并面积最大的完整激活矩形，每条边最长为 128 个方块。 */
public final class GreedyLotMerge {
    public static final int MAX_LOT_SIDE = 128;

    private GreedyLotMerge() {}

    /** 输入数组使用 x * tilesPerAxis + z 索引，合并过程保留原始数组。 */
    public static List<Lot> merge(boolean[] activation, int startX, int startZ,
                                  int tileScale, int cacheScale) {
        int tiles = cacheScale / tileScale;
        int limit = Math.min(tiles, MAX_LOT_SIDE / tileScale);
        boolean[] remaining = activation.clone();
        int[] runs = new int[remaining.length];
        List<Lot> lots = new ArrayList<>();
        while (true) {
            // 统计从每个栅格起沿 Z 轴正方向连续激活的栅格数。
            for (int x = 0; x < tiles; x++) {
                int run = 0;
                for (int z = tiles - 1; z >= 0; z--) {
                    int index = x * tiles + z;
                    run = remaining[index] ? run + 1 : 0;
                    runs[index] = Math.min(run, limit);
                }
            }
            Lot best = null;
            for (int x = 0; x < tiles; x++) {
                for (int z = 0; z < tiles; z++) {
                    int depth = limit;
                    for (int width = 1; width <= limit && x + width <= tiles; width++) {
                        depth = Math.min(depth, runs[(x + width - 1) * tiles + z]);
                        if (depth == 0) break;
                        // 起点和宽度固定时，只需比较最大有效深度对应的矩形。
                        if (better(x, z, width, depth, best)) {
                            best = new Lot(x, z, width, depth);
                        }
                    }
                }
            }
            if (best == null) return List.copyOf(lots);
            for (int x = best.x(); x < best.x() + best.width(); x++) {
                Arrays.fill(remaining, x * tiles + best.z(),
                        x * tiles + best.z() + best.depth(), false);
            }
            lots.add(new Lot(startX + best.x() * tileScale, startZ + best.z() * tileScale,
                    best.width() * tileScale, best.depth() * tileScale));
        }
    }

    // 面积降序、X 升序、Z 升序、宽度降序、深度降序。
    private static boolean better(int x, int z, int width, int depth, Lot best) {
        if (best == null) return true;
        int area = width * depth;
        int bestArea = best.width() * best.depth();
        if (area != bestArea) return area > bestArea;
        if (x != best.x()) return x < best.x();
        if (z != best.z()) return z < best.z();
        if (width != best.width()) return width > best.width();
        return depth > best.depth();
    }
}
