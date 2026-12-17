package cn.jehorstudio.minetale.kernel.dimension.transition;

import org.joml.Quaterniondc;
import org.joml.Vector3d;

public record InitialState(
        Vector3d position,
        Quaterniondc bodyRotation,
        Quaterniondc viewerRotation
) {
}
