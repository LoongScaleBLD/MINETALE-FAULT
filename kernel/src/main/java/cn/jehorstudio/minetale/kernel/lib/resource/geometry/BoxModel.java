package cn.jehorstudio.minetale.kernel.lib.resource.geometry;

import cn.jehorstudio.minetale.kernel.lib.resource.load.Material;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.awt.image.BufferedImage;
import java.util.List;

public final class BoxModel {
    public static final int POSITIVE_X = 0;
    public static final int NEGATIVE_X = 1;
    public static final int POSITIVE_Y = 2;
    public static final int NEGATIVE_Y = 3;
    public static final int POSITIVE_Z = 4;
    public static final int NEGATIVE_Z = 5;

    public record Bone(String name, int parent, Vector3dc offset, Quaterniondc rotation,
                       Vector3dc angles, Vector3dc scale) {
        public Bone(String name, int parent, Vector3dc offset, Quaterniondc rotation) {
            this(name, parent, offset, rotation, new Vector3d(), new Vector3d(1));
        }

        // 保存原始欧拉角，GeckoLib 先逐轴叠加旋转，再按 Z、Y、X 顺序构造姿态
        public static Bone bedrock(String name, int parent, Vector3dc offset, Vector3dc angles, Vector3dc scale) {
            var rotation = new Quaterniond().rotateY(Math.toRadians(-angles.z()))
                    .rotateZ(Math.toRadians(-angles.y())).rotateX(Math.toRadians(-angles.x()));
            return new Bone(name, parent, offset, rotation, angles, scale);
        }

        public Bone {
            angles = new Vector3d(angles);
            scale = new Vector3d(scale);
            offset = new Vector3d(offset);
            rotation = new Quaterniond(rotation);
        }

        public Vector3dc angles() { return new Vector3d(angles); }
        public Vector3dc scale() { return new Vector3d(scale); }
        public Vector3dc offset() { return new Vector3d(offset); }
        public Quaterniondc rotation() { return new Quaterniond(rotation); }
    }

    public record Box(int bone, Vector3dc center, Vector3dc halfSize, Quaterniondc rotation,
                      boolean inverted, List<FaceUV> faces) {
        public Box {
            center = new Vector3d(center);
            halfSize = new Vector3d(halfSize);
            rotation = new Quaterniond(rotation);
            faces = List.copyOf(faces);
            if (faces.size() != 6) throw new IllegalArgumentException("长方体必须包含六个面的纹理信息");
        }

        public Vector3dc center() { return new Vector3d(center); }
        public Vector3dc halfSize() { return new Vector3d(halfSize); }
        public Quaterniondc rotation() { return new Quaterniond(rotation); }
    }

    /**
     * 在局部面上沿下列两个方向分别从端点 0 插值到端点 1，取对应的 U、V。
     * 按 +X、-X、+Y、-Y、+Z、-Z 面排序，方向对依次为
     * (+Y,-Z)、(-Y,-Z)、(-X,-Z)、(+X,-Z)、(+X,-Y)、(+X,+Y)。
     * 反向表面沿用同一组几何面与插值方向。
     */
    public record FaceUV(boolean visible, float u0, float v0, float u1, float v1) {}

    private final String identifier;
    private final List<Bone> bones;
    private final List<Box> boxes;
    private final Material material;

    public BoxModel(
            String identifier,
            List<Bone> bones,
            List<Box> boxes,
            Material material
    ) {
        this.identifier = identifier;
        this.bones = List.copyOf(bones);
        this.boxes = List.copyOf(boxes);
        this.material = material;
    }

    public String identifier() { return identifier; }
    public List<Bone> bones() { return bones; }
    public List<Box> boxes() { return boxes; }
    public Material material() { return material; }

    public int boneIndex(String name) {
        for (int i = 0; i < bones.size(); i++) {
            if (bones.get(i).name().equals(name)) return i;
        }
        return -1;
    }

    public interface State {

        BoxModel model();

        /** 静态模型与参数化边界使用模型自身的初始姿态 */
        default BoxPose poseFrom(State previous, double alpha) { return null; }

        default BoxModel interpolateFrom(
                State previous,
                double alpha
        ) {
            return model();
        }
    }
}
