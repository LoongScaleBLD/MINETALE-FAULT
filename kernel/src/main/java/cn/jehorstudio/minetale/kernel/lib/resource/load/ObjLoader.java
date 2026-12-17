package cn.jehorstudio.minetale.kernel.lib.resource.load;

import cn.jehorstudio.minetale.kernel.lib.resource.Model;
import de.javagl.obj.ObjData;
import de.javagl.obj.ObjReader;
import de.javagl.obj.ObjUtils;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;

public class ObjLoader {
    public static ModelData load(
            InputStream geometry,
            InputStream albedo
    ) throws IOException{
        var obj = ObjUtils.convertToRenderable(ObjReader.read(geometry));
        var mesh = new Mesh(
                ObjData.getVertices(obj),
                ObjData.getNormals(obj),
                ObjData.getTexCoords(obj,2),
                ObjData.getFaceVertexIndices(obj)
        );

        var material = new Material(
                ImageIO.read(albedo)
        );

        return new ModelData(mesh, material);
    }

    public static ModelData load(
            Model.Geckolib model
    ) throws IOException{
        String id = model.getModelID().split(":",2)[1];
        String path ="/assets/model/obj/"+id+"/"+id;

        try(var geometry = ObjLoader.class.getResourceAsStream(path+".obj");
            var albedo = ObjLoader.class.getResourceAsStream(path+".png")) {
            return load(geometry, albedo);
        }
    }
}
