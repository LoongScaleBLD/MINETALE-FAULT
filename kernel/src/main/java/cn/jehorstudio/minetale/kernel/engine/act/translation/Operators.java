package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;
import cn.jehorstudio.minetale.kernel.engine.act.translation.Vectors.Vec3;

import java.util.List;
import java.util.Map;

import static cn.jehorstudio.minetale.kernel.engine.act.DataType.DOUBLE;
import static cn.jehorstudio.minetale.kernel.engine.act.DataType.VEC3;

public final class Operators {

    //类型转换

    public static final BlockDefinition TO_DOUBLE=new BlockDefinition(
            List.of(DataType.INT),
            DataType.DOUBLE,
            (args, blocks) -> "((double)(%s))".formatted(
                    args.getFirst()
            )
    );

    public static final BlockDefinition TO_INT=new BlockDefinition(
            List.of(DataType.DOUBLE),
            DataType.INT,
            (args, blocks) -> "((int)(%s))".formatted(
                    args.getFirst()
            )
    );

    public static final Map<String, BlockDefinition> CALLS=Map.of(
            "toDouble", TO_DOUBLE,
            "toInt", TO_INT
    );

    // 数值运算

    public static int divide(int a, int b){
        return b==0 ? 0 : a/b;
    }

    public static double divide(double a, double b){
        return b==0.0 ? 0.0 : a/b;
    }

    public static int remainder(int a, int b){
        return b==0 ? 0 : a%b;
    }

    public static double remainder(double a, double b){
        return b==0.0 ? 0.0 : a%b;
    }

    // 函数的返回类型取决于 Java 重载解析
    public static int add(int a, int b){ return a+b; }
    public static double add(double a, double b){ return a+b; }
    public static Vec3 add(Vec3 a, Vec3 b){ return a.add(b); }
    public static int subtract(int a, int b){ return a-b; }
    public static double subtract(double a, double b){ return a-b; }
    public static Vec3 subtract(Vec3 a, Vec3 b){ return a.sub(b); }
    public static int multiply(int a, int b){ return a*b; }
    public static double multiply(double a, double b){ return a*b; }
    public static Vec3 multiply(Vec3 a, double b){ return a.mul(b); }
    public static Vec3 multiply(double a, Vec3 b){ return Vec3.scale(a,b); }
    public static Vec3 divide(Vec3 a, double b){ return a.div(b); }
    public static boolean equal(double a, double b){ return a==b; }
    public static boolean equal(boolean a, boolean b){ return a==b; }
    public static boolean equal(String a, String b){ return java.util.Objects.equals(a,b); }
    public static boolean equal(Vec3 a, Vec3 b){ return a.sameComponents(b); }

    public static String deferred(String op, List<String> args){
        String method=switch(op){
            case "+" -> "add";
            case "-" -> "subtract";
            case "*" -> "multiply";
            case "/" -> "divide";
            case "%" -> "remainder";
            case "==", "!=" -> "equal";
            default -> null;
        };
        if (method==null) {
            if (op.equals("!")) return "(!("+args.getFirst()+"))";
            // &&、|| 必须保留短路求值。
            return infix(op).formatted(args.getFirst(),args.getLast());
        }
        return (op.equals("!=") ? "!" : "")+Operators.class.getName()+"."+method+"("+String.join(", ", args)+")";
    }

    // 运算积木构造

    private static BlockDefinition binary(
            DataType input,
            DataType output,
            String template
    ){
        return binary(input, input, output, template);
    }

    private static BlockDefinition binary(
            DataType left,
            DataType right,
            DataType output,
            String template
    ){
        return new BlockDefinition(
                List.of(left, right),
                output,
                (args, blocks) -> template.formatted(
                        args.getFirst(),
                        args.get(1)
                )
        );
    }

    /** 使用Java原生运算符*/
    private static String infix(String operator){
        return "((%s) "+operator+" (%s))";
    }

    /**数值运算*/
    private static List<BlockDefinition> numeric(
            String template,
            boolean comparison
    ){
        return List.of(
                binary(
                        DataType.INT,
                        comparison ? DataType.BOOLEAN : DataType.INT,
                        template
                ),
                binary(
                        DataType.DOUBLE,
                        comparison ? DataType.BOOLEAN : DataType.DOUBLE,
                        template
                )
        );
    }

    private static List<BlockDefinition> withVectors(
            String numericTemplate,
            BlockDefinition... vectors
    ){
        var definitions=new java.util.ArrayList<>(numeric(numericTemplate, false));
        definitions.addAll(List.of(vectors));
        return List.copyOf(definitions);
    }

    /** 相等性比较 */
    private static List<BlockDefinition> equality(String operator){
        String template = infix(operator);

        return List.of(
                binary(DataType.INT, DataType.BOOLEAN, template),
                binary(DataType.DOUBLE, DataType.BOOLEAN, template),
                binary(DataType.BOOLEAN, DataType.BOOLEAN, template),
                binary(
                        DataType.STRING,
                        DataType.BOOLEAN,
                        operator.equals("==")
                                ? "java.util.Objects.equals(%s, %s)"
                                : "(!java.util.Objects.equals(%s, %s))"
                ),
                binary(VEC3, DataType.BOOLEAN, operator.equals("==")
                        ? "(%s).sameComponents(%s)"
                        : "(!(%s).sameComponents(%s))")
        );
    }

    // 运算符

    public static final Map<String, List<BlockDefinition>> OPERATORS=
            Map.ofEntries(
                    // 数值运算
                    Map.entry("+", withVectors(infix("+"),
                            binary(VEC3, VEC3, "(%s).add(%s)"))),
                    Map.entry("-", withVectors(infix("-"),
                            binary(VEC3, VEC3, "(%s).sub(%s)"))),
                    Map.entry("*", withVectors(infix("*"),
                            binary(VEC3, DOUBLE, VEC3, "(%s).mul(%s)"),
                            binary(DOUBLE, VEC3, VEC3, Vec3.class.getCanonicalName()+".scale(%s, %s)"))),
                    Map.entry("/", withVectors(
                            Operators.class.getName()+".divide(%s, %s)",
                            binary(VEC3, DOUBLE, VEC3, "(%s).div(%s)")
                    )),
                    Map.entry("%", numeric(
                            Operators.class.getName()+".remainder(%s, %s)",
                            false
                    )),

                    // 数值比较
                    Map.entry(">", numeric(infix(">"), true)),
                    Map.entry(">=", numeric(infix(">="), true)),
                    Map.entry("<", numeric(infix("<"), true)),
                    Map.entry("<=", numeric(infix("<="), true)),

                    // 相等性比较
                    Map.entry("==", equality("==")),
                    Map.entry("!=", equality("!=")),

                    // 布尔运算
                    Map.entry("&&", List.of(
                            binary(
                                    DataType.BOOLEAN,
                                    DataType.BOOLEAN,
                                    infix("&&")
                            )
                    )),
                    Map.entry("||", List.of(
                            binary(
                                    DataType.BOOLEAN,
                                    DataType.BOOLEAN,
                                    infix("||")
                            )
                    )),
                    Map.entry("!", List.of(
                            new BlockDefinition(
                                    List.of(DataType.BOOLEAN),
                                    DataType.BOOLEAN,
                                    (args, blocks) ->
                                            "(!(%s))".formatted(args.getFirst())
                            )
                    ))
            );
}
