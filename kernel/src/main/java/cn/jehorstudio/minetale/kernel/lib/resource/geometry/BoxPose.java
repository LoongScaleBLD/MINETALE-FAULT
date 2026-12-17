package cn.jehorstudio.minetale.kernel.lib.resource.geometry;

import org.joml.Matrix4d;
import org.joml.Quaterniondc;
import org.joml.Vector3dc;

public final class BoxPose {
    private final BoxModel model;
    private final Matrix4d[] localTransforms;
    private final Matrix4d[] modelTransforms;

    public BoxPose(BoxModel model) {
        this.model = model;
        int count = model.bones().size();
        localTransforms = new Matrix4d[count];
        modelTransforms = new Matrix4d[count];
        for (int i = 0; i < count; i++) {
            localTransforms[i] = new Matrix4d();
            modelTransforms[i] = new Matrix4d();
        }
        reset();
    }

    public BoxModel model() { return model; }

    public void reset() {
        for (int i = 0; i < localTransforms.length; i++) {
            var bone = model.bones().get(i);
            localTransforms[i].translation(bone.offset()).rotate(bone.rotation()).scale(bone.scale());
        }
        update();
    }

    public void setBoneTransform(int bone, Vector3dc position, Quaterniondc rotation, double scale) {
        if (!Double.isFinite(scale) || scale <= 0) throw new IllegalArgumentException("骨骼缩放必须是有限正数");
        localTransforms[bone].translation(position).rotate(rotation).scale(scale);
    }

    /** 动画偏移使用 Bedrock 坐标，先叠加绑定角度，再转换到 DT 空间 */
    public void setBoneAnimation(int index, Vector3dc position, Vector3dc rotation, Vector3dc scale) {
        var bone = model.bones().get(index);
        var r = bone.angles();
        localTransforms[index].translation(bone.offset())
                .translate(-position.x() / 16, -position.z() / 16, position.y() / 16)
                .rotateY(Math.toRadians(-r.z() - rotation.z()))
                .rotateZ(Math.toRadians(-r.y() - rotation.y()))
                .rotateX(Math.toRadians(-r.x() - rotation.x()))
                .scale(scale.x(), scale.z(), scale.y());
    }

    public void update() {
        for (int i = 0; i < localTransforms.length; i++) {
            int parent = model.bones().get(i).parent();
            if (parent < 0) modelTransforms[i].set(localTransforms[i]);
            else modelTransforms[parent].mul(localTransforms[i], modelTransforms[i]);
        }
    }

    public Matrix4d boneTransform(int bone, Matrix4d dest) {
        return dest.set(modelTransforms[bone]);
    }

    public Matrix4d boxTransform(int box, Matrix4d dest) {
        var geometry = model.boxes().get(box);
        return boneTransform(geometry.bone(), dest).translate(geometry.center()).rotate(geometry.rotation());
    }
}
