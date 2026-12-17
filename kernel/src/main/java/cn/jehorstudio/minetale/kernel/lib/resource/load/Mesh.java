package cn.jehorstudio.minetale.kernel.lib.resource.load;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

public record Mesh(
        FloatBuffer positions,
        FloatBuffer normals,
        FloatBuffer texCoords,
        IntBuffer indices
) {
    public int vertexCount(){
        return  positions.remaining()/3;
    }

    public int indexCount(){
        return indices.remaining();
    }
}
