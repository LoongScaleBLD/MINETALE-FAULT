package cn.jehorstudio.minetale.kernel.dimension.worldgen.region.snowdin;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise.*;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping.RemapRange;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping.Terrace;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.HashMap;
import java.util.Map;

public final class SnowdinMath {
    static final double CEIL_HEIGHT_BASE = 72;
    static final double PILLAR_SPACING = 120;
    static final double PILLAR_BODY_RADIUS = 10;
    static final double PILLAR_FOOT_WIDTH = 20;
    static final double PILLAR_HEAD_WIDTH = 16;
    static final double PILLAR_RADIUS_VARIATION = .2;

    private SnowdinMath() {}

    public static final class MountainModel {
        private final long seed;
        private final Perlin2D mountainNoise, exponentNoise, terraceNoise;
        private SupportPillar footprintPillars;

        public MountainModel(long seed) {
            this.seed = seed;
            mountainNoise = new Perlin2D(.006f, seed, new Vector3d());
            exponentNoise = new Perlin2D(.03f, seed + 245, new Vector3d());
            terraceNoise = new Perlin2D(.006f, seed + 83, new Vector3d());
        }

        public SampleMountain sample(double x, double z) {
            var position = new Vector3d(x, 0, z);
            double mountain = sampleMountain(position, mountainNoise, exponentNoise);
            return new SampleMountain(this, x, z, mountain, terraceNoise.sample(position));
        }

        private synchronized boolean footprint(SampleMountain sample) {
            if (footprintPillars == null) footprintPillars = new SupportPillar(seed);
            return samplePillarFootprint(sample, this, footprintPillars);
        }
    }

    public static final class PlainModel {
        private final Flow2D noise;
        private final Perlin2D layer;

        public PlainModel(long seed) {
            noise = new Flow2D(.02f, seed, new Vector3d(), 4, 2f, .2f, 0f, .25f);
            layer = new Perlin2D(.015f, seed + 17, new Vector3d());
        }

        public double height(double x, double z) {
            return samplePlainHeight(new Vector3d(x, 0, z), noise, layer);
        }
    }

    public static final class SwitchMask {
        private final Perlin2D noise;

        public SwitchMask(long seed) {
            noise = new Perlin2D(.0035f, seed + 12, new Vector3d(83, 0, -1.5));
        }

        public double sample(double x, double z) {
            return switchMask(new Vector3d(x, 0, z), noise);
        }
    }

    /** 混合已有样本，mask=0 时 mountain 可为 null；mask=1 时忽略 plainHeight。 */
    public static SampleGround mixGround(double mask, SampleMountain mountain, double plainHeight) {
        if (mask == 0) return new SampleGround(plainHeight, plainHeight, true, false, false);
        double weight = terraceWeight(mountain.shaped, mask, mountain.terraceSample);
        double height = mask == 1 ? mountain.height()
                : mountainHeight(mountain.mountain, mountain.terraced, weight);
        double pillarHeight = mountain.mountain * (60 * 1.5) - 118;
        if (mask != 1) {
            height = plainHeight + (height - plainHeight) * mask;
            pillarHeight = plainHeight + (pillarHeight - plainHeight) * mask;
        }
        double borderWeight = ToolMath.smooth(.15, .5, mask) * (1 - ToolMath.smooth(.5, .85, mask));
        double borderRise = Math.max(0, SnowdinMaterial.PlainPoolLevel + 1 - height) * borderWeight;
        return new SampleGround(height + borderRise, pillarHeight + borderRise,
                mask < .5, mask == 1 && weight == 1, borderWeight > 0);
    }

    public record SampleGround(double height, double pillarGroundHeight,
                        boolean isPlain, boolean isTerrance, boolean isBorder) {}

    static final class CeilingModel {
        private final NativeHetero3D noise;

        CeilingModel(long seed) {
            noise = new NativeHetero3D(.02f, seed, new Vector3d(), 4f, .55f, 2f, 1f);
        }

        boolean isAlwaysSolid(double y) {
            return y >= CEIL_HEIGHT_BASE + 100;
        }

        double height(Vector3dc position, double pillarTransitionLength) {
            return sampleCeilingHeight(position, noise, pillarTransitionLength);
        }
    }

    /** 仅采样水平坐标 (x, z) 的山地—台地模型 */
    public static SampleMountain sampleMountain(long seed, double x, double z) {
        return new MountainModel(seed).sample(x, z);
    }

    /** 平原与山地的混合权重，0 为平原，1 为山地。 */
    public static double switchMask(long seed, double x, double z) {
        return new SwitchMask(seed).sample(x, z);
    }

    public static double samplePlainHeight(long seed, double x, double z) {
        return new PlainModel(seed).height(x, z);
    }

    private static boolean samplePillarFootprint(SampleMountain sample, MountainModel mountain, SupportPillar pillars) {
        long seed = mountain.seed;
        var position = new Vector3d(sample.x, 0, sample.z);
        var cell = pillars.distribution.sample(position);
        double radius = pillars.radius(cell);
        if (cell.distance() < radius) return true;
        if (cell.distance() >= radius + pillars.footWidth) return false;

        double switchMask = switchMask(seed, sample.x, sample.z);
        double plainHeight = switchMask == 1 ? 0 : samplePlainHeight(seed, sample.x, sample.z);
        var ground = mixGround(switchMask, sample, plainHeight);
        double groundHeight = ground.height();
        double pillarGroundHeight = ground.pillarGroundHeight()
                + pillars.groundOffset(cell.center(), mountain, new SwitchMask(seed));

        double footY = Math.floor(groundHeight) + 1;
        if (footY >= pillarGroundHeight + pillars.transitionLength || footY >= CEIL_HEIGHT_BASE + 100) {
            return false;
        }
        position.y = footY;
        double ceilingHeight = CEIL_HEIGHT_BASE;
        if (footY > CEIL_HEIGHT_BASE - pillars.transitionLength) {
            var ceilingNoise = new NativeHetero3D(.02f, seed, new Vector3d(), 4f, .55f, 2f, 1f);
            ceilingHeight = sampleCeilingHeight(position, ceilingNoise, pillars.transitionLength);
        }
        return footY <= ceilingHeight
                && pillars.contains(position, pillarGroundHeight, ceilingHeight, cell.distance(), radius);
    }

    public static final class SampleMountain {
        private final MountainModel model;
        private final double x, z, mountain, shaped, terraced, terraceSample;
        private final boolean isTerrance;
        private final double height;
        private Boolean pillarFootprint;

        private SampleMountain(MountainModel model, double x, double z, double mountain, double terraceSample) {
            this.model = model;
            this.x = x;
            this.z = z;
            this.mountain = mountain;
            this.shaped = Math.pow(Math.max(mountain / 2, 0), .8) * 2;
            this.terraced = terraceHeight(shaped);
            this.terraceSample = terraceSample;
            double terraceWeight = terraceWeight(shaped, 1, terraceSample);
            this.isTerrance = terraceWeight == 1;
            this.height = mountainHeight(mountain, terraced, terraceWeight);
        }

        public boolean isTerrance() {
            return isTerrance;
        }

        public double height() {
            return height;
        }

        /** 首次调用时计算并缓存精确柱脚占地。 */
        public synchronized boolean isPillarFootprint() {
            if (pillarFootprint == null) pillarFootprint = model.footprint(this);
            return pillarFootprint;
        }
    }

    static double switchMask(Vector3dc position, Perlin2D groundSwitchMask) {
        return ToolMath.smooth(-.14, .18, groundSwitchMask.sample(position));
    }

    static double samplePlainHeight(Vector3dc position, Flow2D plainNoise, Perlin2D plainNoiseLayer) {
        return ((plainNoise.sample(position) + 1.001)
                + (plainNoiseLayer.sample(position) + 1.001) * 2) * 5 - 88;
    }

    static double sampleMountain(Vector3dc position, Perlin2D terrain, Perlin2D exponentNoise) {
        double exponent = RemapRange.evaluate(Math.abs(exponentNoise.sample(position)), 0, 1, 1.3, 1, true);
        return Math.pow(terrain.sample(position) + 1, exponent);
    }

    static double terraceHeight(double shaped) {
        return Math.pow(Terrace.evaluate(shaped, .2, 0, 0) / 2, 1 / .8) * 2;
    }

    private static double mountainHeight(double mountain, double terraced, double terraceWeight) {
        return (mountain + (terraced - mountain) * terraceWeight) * (60 * 1.5) - 118;
    }

    static double terraceWeight(double shaped, double switchMask, double noise) {
        return ToolMath.smooth(-.12, .04, noise) * ToolMath.smooth(.55, .85, switchMask)
                * (1 - ToolMath.smooth(1.65, 2.1, shaped));
    }

    static double sampleCeilingHeight(Vector3dc position, NativeHetero3D ceilingNoise,
            double pillarTransitionLength) {
        if (position.y() <= CEIL_HEIGHT_BASE - pillarTransitionLength) return CEIL_HEIGHT_BASE;

        double noise = ceilingNoise.sample(position);
        return CEIL_HEIGHT_BASE + noise * 16;
    }

    static final class SupportPillar {
        private final Map<Vector3dc, Double> groundOffsets = new HashMap<>();

        double groundOffset(Vector3dc center, MountainModel mountain, SwitchMask mask) {
            return groundOffset(center, mountain.mountainNoise, mountain.exponentNoise,
                    mask.noise, mountain.terraceNoise);
        }

        double groundOffset(Vector3dc center, Perlin2D terrainNoise, Perlin2D exponentNoise,
                Perlin2D groundSwitchMask, Perlin2D terraceNoise) {
            Double cached = groundOffsets.get(center);
            if (cached != null) return cached;

            double switchMask = switchMask(center, groundSwitchMask);
            if (switchMask == 0) {
                groundOffsets.put(center, 0.0);
                return 0;
            }
            double mountain = sampleMountain(center, terrainNoise, exponentNoise);
            double shaped = Math.pow(Math.max(mountain / 2, 0), .8) * 2;
            double weight = terraceWeight(shaped, switchMask, terraceNoise.sample(center));
            double offset = (terraceHeight(shaped) - mountain) * weight * (60 * 1.5) * switchMask;
            groundOffsets.put(center, offset);
            return offset;
        }

        private static final double[][] FOOT_CURVE = {
                {0, 0}, {.2064219266, .0465516970}, {.4444953501, .2277586013},
                {.7266052365, .4505168498}, {.8605501056, .7844824791}, {1, 1}
        };
        private static final double[][] HEAD_CURVE = {
                {0, 0}, {.25, .035}, {.5500000119, .1599999964},
                {.7564218640, .5118965507}, {.9499999881, .7799999714}, {1, 1}
        };

        final Voronoi2D distribution;
        private final NativePerlin3D erosion;
        final double spacing, bodyRadius, footWidth, headWidth, transitionLength;
        final double clearance, stalactiteRadius, radiusVariation, erosionDepth, verticalScale;

        SupportPillar(long seed) {
            this(seed, 6.6f);
        }

        double radius(Voronoi2D.Result cell) {
            return bodyRadius * (1 + (2 * cell.color().x() - 1) * radiusVariation);
        }

        double footTop(double groundHeight) {
            return groundHeight + transitionLength;
        }

        SupportPillar(long seed, double stalactiteRadius) {
            this(seed, PILLAR_SPACING, PILLAR_BODY_RADIUS, PILLAR_FOOT_WIDTH, PILLAR_HEAD_WIDTH,
                    30, 1, stalactiteRadius, PILLAR_RADIUS_VARIATION, 2.5, .08f, .35);
        }

        private SupportPillar(
                long seed, double spacing, double bodyRadius, double footWidth,
                double headWidth, double transitionLength, double clearance,
                double stalactiteRadius, double radiusVariation, double erosionDepth,
                float erosionScale, double verticalScale) {
            this.spacing = Math.max(spacing, 1);
            this.bodyRadius = Math.max(bodyRadius, .001);
            this.footWidth = Math.max(footWidth, 0);
            this.headWidth = Math.max(headWidth, 0);
            this.transitionLength = Math.max(transitionLength, .001);
            this.clearance = clearance;
            this.stalactiteRadius = stalactiteRadius;
            this.radiusVariation = ToolMath.clamp(radiusVariation, 0, .9);
            this.erosionDepth = Math.max(erosionDepth, 0);
            this.verticalScale = verticalScale;
            distribution = new Voronoi2D(this.spacing, seed, new Vector3d(), .8);
            erosion = new NativePerlin3D(erosionScale, seed, new Vector3d());
        }

        boolean contains(Vector3dc position, double groundHeight, double ceilingHeight,
                double distance, double radius) {
            if (!isInFootprint(distance, radius)) return false;
            if (distance < radius * .65) return true;
            double aboveGround = position.y() - groundHeight;
            double belowCeiling = ceilingHeight - position.y();
            double foot = curve(FOOT_CURVE, 1 - aboveGround / transitionLength);
            double head = curve(HEAD_CURVE, 1 - belowCeiling / transitionLength);
            double widening = Math.max(foot * footWidth, head * headWidth);
            double protection = 1 - Math.max(foot, head);
            double outerRadius = radius + widening;
            if (distance >= outerRadius) return false;
            if (distance < Math.max(outerRadius - erosionDepth * protection, radius * .65)) return true;
            if (protection == 0 || erosionDepth == 0) return true;
            double noise = Math.min(1, Math.abs(erosion.sample(
                    position.x(), position.y() * verticalScale, position.z())));
            double carvedRadius = Math.max(
                    radius + widening - noise * erosionDepth * protection, radius * .65);
            return distance < carvedRadius;
        }

        double maximumRadius() {
            return bodyRadius * (1 + radiusVariation) + Math.max(footWidth, headWidth);
        }

        boolean isInFootprint(double distance, double radius) {
            return distance < maximumRadius() && distance < radius + Math.max(footWidth, headWidth);
        }

        boolean allowsStalactite(Vector3dc stalactiteCenter) {
            double queryDistance = distribution.sample(stalactiteCenter).distance();
            double exclusionRadius = maximumRadius() + stalactiteRadius + clearance;
            return queryDistance > exclusionRadius;
        }

        private static double curve(double[][] points, double value) {
            double x = ToolMath.clamp(value);
            int i = 0;
            while (i < points.length - 2 && x > points[i + 1][0]) i++;
            double width = points[i + 1][0] - points[i][0];
            double t = (x - points[i][0]) / width;
            double t2 = t * t, t3 = t2 * t;
            return ToolMath.clamp(
                    (2 * t3 - 3 * t2 + 1) * points[i][1]
                    + (t3 - 2 * t2 + t) * width * tangent(points, i)
                    + (3 * t2 - 2 * t3) * points[i + 1][1]
                    + (t3 - t2) * width * tangent(points, i + 1));
        }

        private static double tangent(double[][] points, int i) {
            if (i == 0) return slope(points, 0);
            if (i == points.length - 1) return slope(points, i - 1);
            double left = slope(points, i - 1), right = slope(points, i);
            if (left * right <= 0) return 0;
            double h0 = points[i][0] - points[i - 1][0];
            double h1 = points[i + 1][0] - points[i][0];
            double w0 = 2 * h1 + h0, w1 = h1 + 2 * h0;
            return (w0 + w1) / (w0 / left + w1 / right);
        }

        private static double slope(double[][] points, int i) {
            return (points[i + 1][1] - points[i][1])
                    / (points[i + 1][0] - points[i][0]);
        }

    }

    record SampleStalactite(Vector3dc center, double bottomHeight, boolean isEnabled) {}

    static final class StalactiteDistribution {
        private final Voronoi2D distribution;
        private final double spacing, rootRadius, probability, minLength, maxLength;
        private final double lengthBias, profileExponent, rootHeight;

        StalactiteDistribution(long seed) {
            this(seed, 4.4f);
        }

        SampleStalactite sample(Vector3dc position) {
            var cell = distribution.sample(position);
            if (cell.color().y() >= probability) return new SampleStalactite(cell.center(), rootHeight, false);
            double length = minLength + (maxLength - minLength) * Math.pow(cell.color().x(), lengthBias);
            double radius = rootRadius * length / maxLength;
            if (cell.distance() >= radius) return new SampleStalactite(cell.center(), rootHeight, false);
            double bottom = bottomHeight(cell.distance(), length, radius);
            return new SampleStalactite(cell.center(), bottom, true);
        }

        private StalactiteDistribution(long seed, double rootRadius) {
            this(seed, 33, rootRadius, .4, 1, 6, 59.8, 1, 1, CEIL_HEIGHT_BASE + 26.9, new Vector3d());
        }

        private StalactiteDistribution(
                long seed, double spacing, double rootRadius, double probability,
                double randomness, double minLength, double maxLength, double lengthBias,
                double profileExponent, double rootHeight, Vector3dc offset) {
            this.spacing = Math.max(spacing, .001);
            this.rootRadius = Math.max(rootRadius, .001);
            this.probability = Math.max(0, Math.min(1, probability));
            this.minLength = Math.min(minLength, maxLength);
            this.maxLength = Math.max(minLength, maxLength);
            this.lengthBias = Math.max(lengthBias, .01);
            this.profileExponent = Math.max(profileExponent, .01);
            this.rootHeight = rootHeight;
            distribution = new Voronoi2D(this.spacing, seed, offset, randomness);
        }

        boolean canReach(double y) {
            return y > rootHeight - maxLength;
        }

        private double bottomHeight(double distance, double length, double radius) {
            double profile = Math.max(0, Math.min(1, 1 - distance / radius));
            return rootHeight - Math.pow(profile, profileExponent) * length;
        }
    }
}
