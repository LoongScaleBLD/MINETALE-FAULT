package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin.lib;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin.SnowdinMath;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;

import static cn.jehorstudio.minetale.kernel.dimension.worldgen.lib.GreedyLotMerge.MAX_LOT_SIDE;
import static cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin.SnowtownCache.*;

/** 记录 Snowdin 初采样本，按矩形收益筛选短缺口与凹角，严格确认完整台地栅格后补回。 */
public final class RegretTileRecovery {
    public static final int INVALID_HEIGHT = Integer.MIN_VALUE;
    private static final int MAX_GAP = 2;
    private static final int TILES = SNOWTOWN_CACHE_SCALE / MIN_TILE_SCALE;
    private static final int MAX_SIDE = MAX_LOT_SIDE / MIN_TILE_SCALE;
    private static final int MIN_RECOVERY_AREA = 16 * 16 / (MIN_TILE_SCALE * MIN_TILE_SCALE);

    private final int startX, startZ;
    private final SnowdinMath.SwitchMask switchMask;
    private final SnowdinMath.MountainModel mountainModel;
    private final int[] checkedPoints = new int[TILES * TILES];
    private final short[] heights = new short[TILES * TILES];
    private final boolean[] rejected = new boolean[TILES * TILES];

    /** 每次缓存规划创建一个实例，各高度共享样本和失败结论。 */
    public RegretTileRecovery(int startX, int startZ, long seed) {
        this.startX = startX;
        this.startZ = startZ;
        this.switchMask = new SnowdinMath.SwitchMask(seed);
        this.mountainModel = new SnowdinMath.MountainModel(seed);
    }

    /** 初采与补采共用此入口，返回通过区域掩码、台地与柱脚检查的高度。 */
    public int sample(int tile, int localX, int localZ) {
        int height = sampleHeight(startX + tile / TILES * MIN_TILE_SCALE + localX,
                startZ + tile % TILES * MIN_TILE_SCALE + localZ);
        if (height == INVALID_HEIGHT || (checkedPoints[tile] != 0 && heights[tile] != height)) {
            rejected[tile] = true;
        }
        checkedPoints[tile] |= 1 << (localX * MIN_TILE_SCALE + localZ);
        if (height != INVALID_HEIGHT) heights[tile] = (short) height;
        return height;
    }

    private int sampleHeight(int worldX, int worldZ) {
        if (switchMask.sample(worldX, worldZ) != 1) return INVALID_HEIGHT;
        var sample = mountainModel.sample(worldX, worldZ);
        if (!sample.isTerrance() || sample.isPillarFootprint()) return INVALID_HEIGHT;
        return (short) Math.floor(sample.height());
    }

    private boolean confirm(int tile, short targetHeight) {
        // 任一点失败即可排除整个栅格，各高度共享这个结论。
        if (!canConfirm(tile, targetHeight)) return false;
        for (int x = 0; x < MIN_TILE_SCALE; x++) {
            for (int z = 0; z < MIN_TILE_SCALE; z++) {
                if ((checkedPoints[tile] & (1 << (x * MIN_TILE_SCALE + z))) != 0) continue;
                if (sample(tile, x, z) != targetHeight) return false;
            }
        }
        return true;
    }

    /** 只验证能形成至少 256 方块面积、且局部最大矩形面积增加至少 25% 的修补方案。 */
    public boolean[] recover(boolean[] activation, short targetHeight) {
        int tiles = TILES;
        boolean[] recovered = activation.clone();
        boolean[] potential = activation.clone();
        var candidates = new ArrayList<Integer>();
        for (int x = 0; x < tiles; x++) {
            for (int z = 0; z < tiles; z++) {
                int index = x * tiles + z;
                if (activation[index] || !canConfirm(index, targetHeight)) continue;
                // 全部几何判断读取原始矩阵，补回结果不参与候选扩张。
                boolean left = x > 0 && activation[index - tiles];
                boolean right = x + 1 < tiles && activation[index + tiles];
                boolean back = z > 0 && activation[index - 1];
                boolean front = z + 1 < tiles && activation[index + 1];
                boolean corner = (left || right) && (back || front);
                if (corner || bridgesGap(activation, tiles, x, z, 1, 0)
                        || bridgesGap(activation, tiles, x, z, 0, 1)) {
                    potential[index] = true;
                    candidates.add(index);
                }
            }
        }
        if (candidates.isEmpty()) return recovered;

        // 预计算沿 Z 轴的可用范围，仅在候选附近搜索包含该候选的最大潜在矩形。
        int[] leftRuns = new int[potential.length];
        int[] rightRuns = new int[potential.length];
        for (int x = 0; x < tiles; x++) {
            int left = 0, right = 0;
            for (int z = 0; z < tiles; z++) {
                int index = x * tiles + z;
                leftRuns[index] = left = potential[index] ? left + 1 : 0;
                int reverse = x * tiles + tiles - 1 - z;
                rightRuns[reverse] = right = potential[reverse] ? right + 1 : 0;
            }
        }

        var plans = new ArrayList<Rectangle>();
        var seen = new HashSet<Rectangle>();
        for (int candidate : candidates) {
            Rectangle rectangle = largestPotential(candidate, leftRuns, rightRuns);
            if (rectangle.area() < MIN_RECOVERY_AREA || !seen.add(rectangle)) continue;
            int existingArea = largestExisting(activation, rectangle);
            if (rectangle.area() * 4 >= existingArea * 5) plans.add(rectangle);
        }
        plans.sort(Comparator.comparingInt(Rectangle::area).reversed()
                .thenComparingInt(Rectangle::x).thenComparingInt(Rectangle::z)
                .thenComparing(Comparator.comparingInt(Rectangle::width).reversed())
                .thenComparing(Comparator.comparingInt(Rectangle::depth).reversed()));
        boolean repaired = false;
        for (Rectangle plan : plans) {
            if (repaired && plan.area() * 4 < largestExisting(recovered, plan) * 5) continue;
            if (!possible(recovered, plan, targetHeight)) continue;
            if (!confirmPlan(recovered, plan, targetHeight)) continue;
            for (int x = plan.x(); x < plan.x() + plan.width(); x++) {
                for (int z = plan.z(); z < plan.z() + plan.depth(); z++) {
                    recovered[x * tiles + z] = true;
                }
            }
            repaired = true;
        }
        return recovered;
    }

    private boolean canConfirm(int tile, short height) {
        return !rejected[tile] && (checkedPoints[tile] == 0 || heights[tile] == height);
    }

    private boolean possible(boolean[] active, Rectangle rectangle, short height) {
        for (int x = rectangle.x(); x < rectangle.x() + rectangle.width(); x++) {
            for (int z = rectangle.z(); z < rectangle.z() + rectangle.depth(); z++) {
                int index = x * TILES + z;
                if (!active[index] && !canConfirm(index, height)) return false;
            }
        }
        return true;
    }

    private boolean confirmPlan(boolean[] active, Rectangle rectangle, short height) {
        for (int x = rectangle.x(); x < rectangle.x() + rectangle.width(); x++) {
            for (int z = rectangle.z(); z < rectangle.z() + rectangle.depth(); z++) {
                int index = x * TILES + z;
                if (!active[index] && !confirm(index, height)) return false;
            }
        }
        return true;
    }

    private static Rectangle largestPotential(int tile, int[] leftRuns, int[] rightRuns) {
        int targetX = tile / TILES, targetZ = tile % TILES;
        Rectangle best = new Rectangle(targetX, targetZ, 1, 1);
        for (int x0 = Math.max(0, targetX - MAX_SIDE + 1); x0 <= targetX; x0++) {
            int left = MAX_SIDE, right = MAX_SIDE;
            for (int x1 = x0; x1 < TILES && x1 < x0 + MAX_SIDE; x1++) {
                left = Math.min(left, leftRuns[x1 * TILES + targetZ]);
                right = Math.min(right, rightRuns[x1 * TILES + targetZ]);
                if (left == 0 || right == 0) break;
                if (x1 < targetX) continue;
                int width = x1 - x0 + 1;
                int depth = Math.min(MAX_SIDE, left + right - 1);
                int z0 = Math.max(targetZ - left + 1, targetZ - depth + 1);
                int area = width * depth;
                if (area > best.area() || (area == best.area()
                        && (x0 < best.x() || (x0 == best.x()
                        && (z0 < best.z() || (z0 == best.z() && width > best.width())))))) {
                    best = new Rectangle(x0, z0, width, depth);
                }
            }
        }
        return best;
    }

    private static int largestExisting(boolean[] active, Rectangle bounds) {
        int best = 0;
        int[] heights = new int[bounds.depth()];
        for (int x = bounds.x(); x < bounds.x() + bounds.width(); x++) {
            for (int z = 0; z < bounds.depth(); z++) {
                heights[z] = active[x * TILES + bounds.z() + z] ? heights[z] + 1 : 0;
                int width = heights[z];
                for (int start = z; start >= 0 && width > 0; start--) {
                    width = Math.min(width, heights[start]);
                    best = Math.max(best, width * (z - start + 1));
                }
            }
        }
        return best;
    }

    private record Rectangle(int x, int z, int width, int depth) {
        int area() { return width * depth; }
    }

    // 同一行或列的缺口两端必须已经激活，缺口总宽度最多为两个栅格。
    private static boolean bridgesGap(boolean[] active, int tiles, int x, int z, int dx, int dz) {
        int before = distance(active, tiles, x, z, -dx, -dz);
        if (before == 0) return false;
        int after = distance(active, tiles, x, z, dx, dz);
        return after != 0 && before + after - 1 <= MAX_GAP;
    }

    private static int distance(boolean[] active, int tiles, int x, int z, int dx, int dz) {
        for (int distance = 1; distance <= MAX_GAP; distance++) {
            int nextX = x + dx * distance;
            int nextZ = z + dz * distance;
            if (nextX < 0 || nextZ < 0 || nextX >= tiles || nextZ >= tiles) return 0;
            if (active[nextX * tiles + nextZ]) return distance;
        }
        return 0;
    }
}
