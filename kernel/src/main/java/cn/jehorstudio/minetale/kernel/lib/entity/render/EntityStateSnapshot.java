package cn.jehorstudio.minetale.kernel.lib.entity.render;

import org.joml.Quaterniondc;
import org.joml.Vector3dc;

public record EntityStateSnapshot(
        Vector3dc position,
        Quaterniondc rotation,
        Vector3dc scale
) {
}
