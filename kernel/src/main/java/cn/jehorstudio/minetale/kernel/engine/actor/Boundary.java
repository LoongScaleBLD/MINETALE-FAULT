package cn.jehorstudio.minetale.kernel.engine.actor;

import cn.jehorstudio.minetale.kernel.engine.actor.property.Material;
import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import cn.jehorstudio.minetale.kernel.lib.resource.geometry.BoxModel;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Boundary extends DtActor {

    private Dimensions dimensions;

    private final EdgeType edgeType;
    private final AppearanceType appearanceType;
    private final CollisionType collisionType;

    public enum EdgeType {
        OUTER,
        INNER,
        CENTRAL
    }

    public enum AppearanceType {
        FRAME,
        SOLID
    }

    public enum CollisionType {
        FRAME,
        SOLID,
        VOID
    }

    @Override
    public void setModel(Model model) {
        throw new IllegalStateException(
                "意外的调用: Boundary不能设置模型"
        );
    }

    public Boundary(
            Vector3d initPosition,
            Quaterniond initRotation,
            EdgeType edgeType,
            AppearanceType appearanceType,
            CollisionType collisionType,
            double thickness,
            double topDistance,
            double bottomDistance,
            double leftDistance,
            double rightDistance,
            double forwardDistance,
            double backDistance
    ) {
        super(initPosition, initRotation);

        this.edgeType = Objects.requireNonNull(edgeType);
        this.appearanceType = Objects.requireNonNull(appearanceType);
        this.collisionType = Objects.requireNonNull(collisionType);

        dimensions = new Dimensions(
                thickness,
                topDistance, bottomDistance,
                leftDistance, rightDistance,
                forwardDistance, backDistance
        );
        super.setMaterial(new Material.Properties(
                Material.BlendMode.OVERRIDE,
                new Vector3d(1.0),
                1.0,
                0.0,
                0.0,
                0.0
        ));

        rebuildModel();
    }

    public Boundary(
            Vector3d initPosition,
            Quaterniond initRotation,
            EdgeType edgeType,
            AppearanceType appearanceType,
            CollisionType collisionType,
            double thickness,
            double scale
    ) {
        this(
                initPosition, initRotation,
                edgeType, appearanceType, collisionType,
                thickness,
                scale, scale,
                scale, scale,
                scale, scale
        );
    }

    /** 单位边界框 */
    public Boundary(
            Vector3d initPosition,
            Quaterniond initRotation
    ) {
        this(
                initPosition, initRotation,
                EdgeType.CENTRAL,
                AppearanceType.FRAME,
                CollisionType.FRAME,
                0.1, 1
        );
    }

    // === 尺寸数据 ===

    public record Dimensions(
            double thickness,
            double top,
            double bottom,
            double left,
            double right,
            double forward,
            double back
    ) {
        public Dimensions {
            validate(thickness);
            validate(top);
            validate(bottom);
            validate(left);
            validate(right);
            validate(forward);
            validate(back);
        }

        private static void validate(double value) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException(
                        "非法Boundary尺寸: " + value
                );
            }
        }

        public Dimensions lerp(Dimensions to, double alpha) {
            return new Dimensions(
                    mix(thickness, to.thickness, alpha),
                    mix(top, to.top, alpha),
                    mix(bottom, to.bottom, alpha),
                    mix(left, to.left, alpha),
                    mix(right, to.right, alpha),
                    mix(forward, to.forward, alpha),
                    mix(back, to.back, alpha)
            );
        }
    }

    private static double mix(double a, double b, double alpha) {
        return a * (1.0 - alpha) + b * alpha;
    }

    public Dimensions dimensions() {
        return dimensions;
    }

    private GeneratedModel generatedModel;
    public GeneratedModel generatedModel() {
        return generatedModel;
    }

    private void updateDimensions(Dimensions next) {
        if (dimensions.equals(next)) return;

        dimensions = next;
        rebuildModel();
    }

    // === Getter ===

    public double thickness() {
        return dimensions.thickness();
    }

    public double topDistance() {
        return dimensions.top();
    }

    public double bottomDistance() {
        return dimensions.bottom();
    }

    public double leftDistance() {
        return dimensions.left();
    }

    public double rightDistance() {
        return dimensions.right();
    }

    public double forwardDistance() {
        return dimensions.forward();
    }

    public double backDistance() {
        return dimensions.back();
    }

    public EdgeType edgeType() {
        return edgeType;
    }

    public AppearanceType appearanceType() {
        return appearanceType;
    }

    public CollisionType collisionType() {
        return collisionType;
    }

    /** 符号表示边界是否发生翻转。 */
    public double width() {
        return leftDistance() + rightDistance();
    }

    public double height() {
        return topDistance() + bottomDistance();
    }

    public double depth() {
        return forwardDistance() + backDistance();
    }

    // === 单方向设置 ===

    public void setTopDistance(double value) {
        setTopBottom(value, bottomDistance());
    }

    public void setBottomDistance(double value) {
        setTopBottom(topDistance(), value);
    }

    public void setLeftDistance(double value) {
        setLeftRight(value, rightDistance());
    }

    public void setRightDistance(double value) {
        setLeftRight(leftDistance(), value);
    }

    public void setForwardDistance(double value) {
        setForwardBack(value, backDistance());
    }

    public void setBackDistance(double value) {
        setForwardBack(forwardDistance(), value);
    }

    // === 双方向设置 ===

    public void setTopBottom(double top, double bottom) {
        setAll(
                top, bottom,
                leftDistance(), rightDistance(),
                forwardDistance(), backDistance()
        );
    }

    public void setTopBottom(double value) {
        setTopBottom(value, value);
    }

    public void setLeftRight(double left, double right) {
        setAll(
                topDistance(), bottomDistance(),
                left, right,
                forwardDistance(), backDistance()
        );
    }

    public void setLeftRight(double value) {
        setLeftRight(value, value);
    }

    public void setForwardBack(double forward, double back) {
        setAll(
                topDistance(), bottomDistance(),
                leftDistance(), rightDistance(),
                forward, back
        );
    }

    public void setForwardBack(double value) {
        setForwardBack(value, value);
    }

    // === 整体设置 ===

    public void setAll(
            double thickness,
            double top, double bottom,
            double left, double right,
            double forward, double back
    ) {
        updateDimensions(new Dimensions(
                thickness,
                top, bottom,
                left, right,
                forward, back
        ));
    }

    public void setAll(
            double top, double bottom,
            double left, double right,
            double forward, double back
    ) {
        setAll(
                thickness(),
                top, bottom,
                left, right,
                forward, back
        );
    }

    /** 分别设置三个轴的对称距离。 */
    public void setAll(double x, double y, double z) {
        setAll(z, z, x, x, y, y);
    }

    public void setAll(double value) {
        setAll(value, value, value);
    }

    public void setThickness(double value) {
        setAll(
                value,
                topDistance(), bottomDistance(),
                leftDistance(), rightDistance(),
                forwardDistance(), backDistance()
        );
    }

    // === 单方向扩张 ===

    public void expandTop(double amount) {
        setTopDistance(topDistance() + amount);
    }

    public void expandBottom(double amount) {
        setBottomDistance(bottomDistance() + amount);
    }

    public void expandLeft(double amount) {
        setLeftDistance(leftDistance() + amount);
    }

    public void expandRight(double amount) {
        setRightDistance(rightDistance() + amount);
    }

    public void expandForward(double amount) {
        setForwardDistance(forwardDistance() + amount);
    }

    public void expandBack(double amount) {
        setBackDistance(backDistance() + amount);
    }

    // === 双方向扩张 ===

    public void expandTopBottom(double top, double bottom) {
        setTopBottom(
                topDistance() + top,
                bottomDistance() + bottom
        );
    }

    public void expandTopBottom(double amount) {
        expandTopBottom(amount, amount);
    }

    public void expandLeftRight(double left, double right) {
        setLeftRight(
                leftDistance() + left,
                rightDistance() + right
        );
    }

    public void expandLeftRight(double amount) {
        expandLeftRight(amount, amount);
    }

    public void expandForwardBack(double forward, double back) {
        setForwardBack(
                forwardDistance() + forward,
                backDistance() + back
        );
    }

    public void expandForwardBack(double amount) {
        expandForwardBack(amount, amount);
    }

    // === 整体扩张 ===

    public void expandAll(
            double top, double bottom,
            double left, double right,
            double forward, double back
    ) {
        setAll(
                topDistance() + top,
                bottomDistance() + bottom,
                leftDistance() + left,
                rightDistance() + right,
                forwardDistance() + forward,
                backDistance() + back
        );
    }

    public void expandAll(double x, double y, double z) {
        expandAll(z, z, x, x, y, y);
    }

    public void expandAll(double amount) {
        expandAll(amount, amount, amount);
    }

    public void expandThickness(double amount) {
        setThickness(thickness() + amount);
    }

    // === 模型数据 ===

    /** 局部空间长方体 */
    public record Cuboid(
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ
    ) {
        public Vector3d center() {
            return new Vector3d(
                    (minX + maxX) * 0.5,
                    (minY + maxY) * 0.5,
                    (minZ + maxZ) * 0.5
            );
        }

        public Vector3d size() {
            return new Vector3d(
                    maxX - minX,
                    maxY - minY,
                    maxZ - minZ
            );
        }

        public boolean hasVolume() {
            return maxX > minX
                    && maxY > minY
                    && maxZ > minZ;
        }

        public boolean hasArea() {
            int count = 0;

            if (maxX > minX) count++;
            if (maxY > minY) count++;
            if (maxZ > minZ) count++;

            return count >= 2;
        }
    }

    /** 程序化模型数据，直接交给渲染快照 */
    public record GeneratedModel(
            Dimensions dimensions,
            EdgeType edgeType,
            AppearanceType appearanceType,
            CollisionType collisionType,
            List<Cuboid> appearance,
            List<Cuboid> collision,
            BoxModel model
    ) implements BoxModel.State {

        public GeneratedModel {
            appearance = List.copyOf(appearance);
            collision = List.copyOf(collision);
        }

        @Override
        public BoxModel interpolateFrom(
                BoxModel.State previous,
                double alpha
        ) {
            if (!(previous instanceof GeneratedModel from)
                    || from == this
                    || alpha >= 1.0
                    || from.edgeType() != edgeType
                    || from.appearanceType() != appearanceType) {
                return model;
            }

            if (alpha <= 0.0) {
                return from.model();
            }

            if (from.dimensions().equals(dimensions)) {
                return model;
            }

            return createModel(
                    interpolateAppearance(from, this, alpha)
            );
        }
    }

    // === 几何生成 ===

    private record Span(double min, double max) {

        static Span of(double a, double b) {
            return new Span(
                    Math.min(a, b),
                    Math.max(a, b)
            );
        }
    }

    /** 一个轴被划分为两个边界区域和一个中间区域 */
    private record Axis(
            Span low,
            Span middle,
            Span high
    ) {
        Span all() {
            return new Span(low.min(), high.max());
        }

        List<Span> ends() {
            return List.of(low, high);
        }
    }

    private record Axes(Axis x, Axis y, Axis z) {}

    private static Axis createAxis(
            double a,
            double b,
            double thickness,
            EdgeType edgeType
    ) {
        // 保留轴的方向，允许两个边界交换位置
        double direction = b >= a ? 1.0 : -1.0;

        double outward = switch (edgeType) {
            case OUTER -> thickness;
            case CENTRAL -> thickness * 0.5;
            case INNER -> 0.0;
        };

        double inward = thickness - outward;

        Span first = Span.of(
                a - direction * outward,
                a + direction * inward
        );

        Span second = Span.of(
                b - direction * inward,
                b + direction * outward
        );

        Span low;
        Span high;

        if (first.min() <= second.min()) {
            low = first;
            high = second;
        } else {
            low = second;
            high = first;
        }

        // 两个边界之间仍有间隙
        if (low.max() <= high.min()) {
            return new Axis(
                    low,
                    new Span(low.max(), high.min()),
                    high
            );
        }

        double split = mix(
                high.min(),
                Math.min(low.max(), high.max()),
                0.5
        );

        return new Axis(
                new Span(low.min(), split),
                new Span(split, split),
                new Span(
                        split,
                        Math.max(low.max(), high.max())
                )
        );
    }

    private static Axes createAxes(
            Dimensions d,
            EdgeType edgeType
    ) {
        return new Axes(
                createAxis(
                        -d.left(), d.right(),
                        d.thickness(), edgeType
                ),
                createAxis(
                        -d.back(), d.forward(),
                        d.thickness(), edgeType
                ),
                createAxis(
                        -d.bottom(), d.top(),
                        d.thickness(), edgeType
                )
        );
    }

    private static Cuboid cuboid(Span x, Span y, Span z) {
        return new Cuboid(
                x.min(), y.min(), z.min(),
                x.max(), y.max(), z.max()
        );
    }

    /** 由12条棱组成的边界框 */
    private static List<Cuboid> createFrame(Axes axes) {

        Axis x = axes.x();
        Axis y = axes.y();
        Axis z = axes.z();

        List<Cuboid> parts = new ArrayList<>(12);

        for (var sy : y.ends()) {
            for (var sz : z.ends()) {
                parts.add(cuboid(x.all(), sy, sz));
            }
        }

        for (var sx : x.ends()) {
            for (var sz : z.ends()) {
                parts.add(cuboid(sx, y.middle(), sz));
            }
        }

        for (var sx : x.ends()) {
            for (var sy : y.ends()) {
                parts.add(cuboid(sx, sy, z.middle()));
            }
        }

        return List.copyOf(parts);
    }

    /** 由6个面组成的封闭外壳 */
    private static List<Cuboid> createSolid(Axes axes) {

        Axis x = axes.x();
        Axis y = axes.y();
        Axis z = axes.z();

        return List.of(
                cuboid(x.low(), y.all(), z.all()),
                cuboid(x.high(), y.all(), z.all()),

                cuboid(x.middle(), y.low(), z.all()),
                cuboid(x.middle(), y.high(), z.all()),

                cuboid(x.middle(), y.middle(), z.low()),
                cuboid(x.middle(), y.middle(), z.high())
        );
    }

    private static List<Cuboid> createAppearance(
            Axes axes,
            AppearanceType type
    ) {
        return switch (type) {
            case FRAME -> createFrame(axes);
            case SOLID -> createSolid(axes);
        };
    }



    // === 渲染插值 ===

    public static List<Cuboid> interpolateAppearance(
            GeneratedModel from,
            GeneratedModel to,
            double alpha
    ) {
        if (from == null || from == to || alpha >= 1.0) {
            return to.appearance();
        }

        if (from.edgeType() != to.edgeType()
                || from.appearanceType() != to.appearanceType()) {
            return to.appearance();
        }

        if (alpha <= 0.0) {
            return from.appearance();
        }

        if (from.dimensions().equals(to.dimensions())) {
            return to.appearance();
        }

        var dimensions = from.dimensions().lerp(
                to.dimensions(),
                alpha
        );

        return createAppearance(
                createAxes(dimensions, to.edgeType()),
                to.appearanceType()
        );
    }

    private static final List<BoxModel.Bone> BONES =
            List.of(new BoxModel.Bone(
                    "root",
                    -1,
                    new Vector3d(),
                    new Quaterniond()
            ));

    private static BoxModel createModel(List<Cuboid> parts) {
        List<BoxModel.Box> boxes =
                new ArrayList<>(parts.size());

        for (var part : parts) {

            if (!part.hasArea()) continue;

            var halfSize = part.size().mul(0.5);

            var x = new BoxModel.FaceUV(
                    halfSize.y > 0 && halfSize.z > 0,
                    0, 0, 1, 1
            );

            var y = new BoxModel.FaceUV(
                    halfSize.x > 0 && halfSize.z > 0,
                    0, 0, 1, 1
            );

            var z = new BoxModel.FaceUV(
                    halfSize.x > 0 && halfSize.y > 0,
                    0, 0, 1, 1
            );

            boxes.add(new BoxModel.Box(
                    0,
                    part.center(),
                    halfSize,
                    new Quaterniond(),
                    false,
                    List.of(x, x, y, y, z, z)
            ));
        }

        return new BoxModel(
                "minetale:procedural/boundary",
                BONES,
                boxes,
                cn.jehorstudio.minetale.kernel.lib.resource.load.Material.WHITE
        );
    }

    private void rebuildModel() {
        var axes = createAxes(dimensions, edgeType);

        var appearance = createAppearance(
                axes, appearanceType
        );

        var collision = switch (collisionType) {
            case FRAME ->
                    appearanceType == AppearanceType.FRAME
                            ? appearance
                            : createFrame(axes);

            case SOLID ->
                    appearanceType == AppearanceType.SOLID
                            ? appearance
                            : createSolid(axes);

            case VOID -> List.<Cuboid>of();
        };

        generatedModel = new GeneratedModel(
                dimensions,
                edgeType,
                appearanceType,
                collisionType,
                appearance,
                collision,
                createModel(appearance)
        );

        setModelState(generatedModel);
    }
}