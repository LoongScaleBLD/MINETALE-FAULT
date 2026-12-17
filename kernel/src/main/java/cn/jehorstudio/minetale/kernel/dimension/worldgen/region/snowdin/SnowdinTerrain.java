package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.PipelineContext;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.region.Terrain;
import org.joml.Vector3d;

import static cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin.SnowdinMath.*;

public class SnowdinTerrain implements Terrain {
    public static final int GROUND = 1;
    public static final int PILLAR = 1 << 1;
    public static final int CEILING = 1 << 2;
    public static final int STALACTITE = 1 << 3;

    public static final int PLAIN = 1;
    public static final int MOUNTAIN = 1 << 1;
    public static final int TERRACE = 1 << 2;
    public static final int BORDER = 1 << 3;

    @Override
    public void process(PipelineContext context) {
        long seed= context.seed();
        var mountainModel = new MountainModel(seed);
        var plainModel = new PlainModel(seed);
        var switchMask = new SwitchMask(seed);
        var ceilingModel = new CeilingModel(seed);
        var stalactites = new StalactiteDistribution(seed);
        var pillars = new SupportPillar(seed);
        var position = new Vector3d();

        for (int x = context.startX; x < context.startX + 16; x++) {
            for (int z = context.startZ; z < context.startZ + 16; z++) {
                sampleColumn(x, z, context, position, mountainModel, plainModel, switchMask, ceilingModel, stalactites, pillars);
            }
        }
    }

    private void sampleColumn(
            int x, int z, PipelineContext context, Vector3d position,
            MountainModel mountainModel, PlainModel plainModel, SwitchMask switchMask,
            CeilingModel ceilingModel,
            StalactiteDistribution stalactites,
            SupportPillar pillars
    ) {
        position.set(x, 0, z);
        // 仅依赖 XZ 的值每列计算一次，三维噪声保留在 Y 循环中。
        double mask = switchMask.sample(x, z);
        var mountain = mask == 0 ? null : mountainModel.sample(x, z);
        double plainHeight = mask == 1 ? 0 : plainModel.height(x, z);
        var groundSample = mixGround(mask, mountain, plainHeight);
        double groundHeight = groundSample.height();
        context.addMask2D((byte) (groundSample.isPlain() ? PLAIN
                : groundSample.isTerrance() ? TERRACE : MOUNTAIN), x, z);
        if (groundSample.isBorder()) context.addMask2D((byte) BORDER, x, z);
        double pillarGroundHeight = groundSample.pillarGroundHeight();
        var pillarCell = pillars.distribution.sample(position);
        double pillarRadius = pillars.radius(pillarCell);
        boolean pillarCandidate = pillars.isInFootprint(pillarCell.distance(), pillarRadius);
        if (pillarCandidate) {
            pillarGroundHeight += pillars.groundOffset(pillarCell.center(), mountainModel, switchMask);
        }
        // 柱身不适用地面高度
        short columnGroundHeight = pillarCell.distance() < pillarRadius
                ? PipelineContext.NO_GROUND_HEIGHT : (short) Math.floor(groundHeight);
        var stalactiteSample = stalactites.sample(position);
        double stalactiteBottom = stalactiteSample.bottomHeight();
        boolean allowsStalactite = stalactiteSample.isEnabled()
                && pillars.allowsStalactite(stalactiteSample.center());
        double pillarFootTop = pillars.footTop(pillarGroundHeight);

        for (int y = context.minY; y < context.minY + context.height; y++) {
            if (ceilingModel.isAlwaysSolid(y)) {
                writeResult(context, x, y, z, false, false, true, false);
                continue;
            }

            position.y = y;
            boolean ground = y <= groundHeight;

            if (ground && !stalactites.canReach(y)) {
                writeResult(context, x, y, z, true, false, false, false);
                continue;
            }

            double ceilingHeight = ceilingModel.height(position, pillars.transitionLength);
            if (y > ceilingHeight) {
                writeResult(context, x, y, z, ground, false, true, false);
                continue;
            }

            boolean pillar = !ground && pillarCandidate && pillars.contains(position, pillarGroundHeight, ceilingHeight,
                    pillarCell.distance(), pillarRadius);
            // 沿地面向上记录连续的柱脚方块，避免记录到柱头。
            if (columnGroundHeight != PipelineContext.NO_GROUND_HEIGHT
                    && pillar && y == columnGroundHeight + 1
                    && y < pillarFootTop) {
                columnGroundHeight = (short) y;
            }
            boolean stalactite = allowsStalactite && stalactites.canReach(y) && y > stalactiteBottom;
            boolean pillarMask = pillar && y < ceilingHeight;

            writeResult(context, x, y, z,
                    ground, pillarMask, false, stalactite);
        }
        context.setGroundHeight(columnGroundHeight, x, z);
        if (columnGroundHeight == PipelineContext.NO_GROUND_HEIGHT || columnGroundHeight > Math.floor(groundHeight)) {
            context.setMask2D((byte) (context.getMask2D(x, z) & ~TERRACE), x, z);
        }
    }

    private static void writeResult(PipelineContext context, int x, int y, int z,
                                    boolean ground, boolean pillar, boolean ceiling, boolean stalactite) {

        if (ground) context.addMask3D((byte) GROUND, x, y, z);
        if (pillar) context.addMask3D((byte) PILLAR, x, y, z);
        if (ceiling) context.addMask3D((byte) CEILING, x, y, z);
        if (stalactite) context.addMask3D((byte) STALACTITE, x, y, z);
    }
}
