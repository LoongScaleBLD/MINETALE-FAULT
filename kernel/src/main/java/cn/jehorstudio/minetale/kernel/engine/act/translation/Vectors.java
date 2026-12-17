package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.List;
import java.util.Map;

import static cn.jehorstudio.minetale.kernel.engine.act.DataType.DOUBLE;
import static cn.jehorstudio.minetale.kernel.engine.act.DataType.VEC3;

public final class Vectors {
    public static final Map<String, BlockDefinition> CALLS=Map.of(
            "vec3", new BlockDefinition(
                    List.of(DOUBLE, DOUBLE, DOUBLE), VEC3,
                    (args, blocks) -> "new "+Vec3.class.getCanonicalName()+"("+String.join(", ", args)+")"
            ),
            "x", method("x", DOUBLE),
            "y", method("y", DOUBLE),
            "z", method("z", DOUBLE),
            "length", method("length", DOUBLE),
            "distance", method("distance", DOUBLE, VEC3),
            "normalize", method("normalize", VEC3),
            "dot", method("dot", DOUBLE, VEC3),
            "cross", method("cross", VEC3, VEC3),
            "lerp", method("lerp", VEC3, VEC3, DOUBLE)
    );

    private static BlockDefinition method(String name, DataType result, DataType... arguments){
        var parameters=new java.util.ArrayList<DataType>();
        parameters.add(VEC3);
        parameters.addAll(List.of(arguments));
        return new BlockDefinition(List.copyOf(parameters), result, (args, blocks) ->
                "(%s).%s(%s)".formatted(
                        args.getFirst(), name, String.join(", ", args.subList(1, args.size()))
                )
        );
    }

    public record Vec3(double x, double y, double z) {
        public static final Vec3 ZERO = new Vec3(0.0, 0.0, 0.0);

        public Vec3(Vector3dc vector){
            this(vector.x(), vector.y(), vector.z());
        }

        public Vector3d toVector(){
            return new Vector3d(x, y, z);
        }

        public Vec3 add(Vec3 other){
            return new Vec3(x+other.x, y+other.y, z+other.z);
        }

        public Vec3 sub(Vec3 other){
            return new Vec3(x-other.x, y-other.y, z-other.z);
        }

        public Vec3 mul(double factor){
            return new Vec3(toVector().mul(factor));
        }

        public static Vec3 scale(double factor, Vec3 vector){
            return vector.mul(factor);
        }

        public Vec3 div(double divisor){
            return divisor==0.0 ? ZERO : new Vec3(x/divisor, y/divisor, z/divisor);
        }

        public boolean sameComponents(Vec3 other){
            return x==other.x && y==other.y && z==other.z;
        }

        public double length(){
            return Vector3d.length(x, y, z);
        }

        public double distance(Vec3 other){
            return Vector3d.distance(x, y, z, other.x, other.y, other.z);
        }

        public Vec3 normalize(){
            double scale=Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
            if (scale==0.0) return ZERO;
            return new Vec3(new Vector3d(x/scale, y/scale, z/scale).normalize());
        }

        public double dot(Vec3 other){
            return toVector().dot(other.x, other.y, other.z);
        }

        public Vec3 cross(Vec3 other){
            return new Vec3(toVector().cross(other.x, other.y, other.z));
        }

        public Vec3 lerp(Vec3 other, double factor){
            return new Vec3(toVector().lerp(other.toVector(), factor));
        }
    }
}
