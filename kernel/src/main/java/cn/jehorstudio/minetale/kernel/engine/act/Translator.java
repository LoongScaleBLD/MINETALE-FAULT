package cn.jehorstudio.minetale.kernel.engine.act;

import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTBaseVisitor;
import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTParser;
import cn.jehorstudio.minetale.kernel.engine.act.translation.*;
import cn.jehorstudio.minetale.kernel.engine.action.*;
import cn.jehorstudio.minetale.kernel.engine.actor.Boundary;
import cn.jehorstudio.minetale.kernel.engine.actor.DtActor;
import cn.jehorstudio.minetale.kernel.engine.actor.Scene;
import cn.jehorstudio.minetale.kernel.engine.actor.collision.CollisionCompile;
import cn.jehorstudio.minetale.kernel.engine.actor.light.Light;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import org.antlr.v4.runtime.ParserRuleContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class Translator extends ACTBaseVisitor<String>{

    private static final String SCENE_CLASS_NAME="GeneratedScene";

    private static String actorClassName(int index){
        return "GeneratedActor"+index;
    }

    private String ownerType;

    private CollisionCompile.Builder compilation;

    /**场景中可用的积木类别*/
    public static final Map<String, BlockDefinition> SCENE_CALLS=
            Stream.of(
                            Control.CALLS,
                            Operators.CALLS,
                            Actors.CALLS,
                            Events.CALLS,
                            Vectors.CALLS,
                            Lights.FOG_CALLS,
                            Camera.CALLS,
                            Sensing.CALLS
                    )
                    .flatMap(map -> map.entrySet().stream())
                    .collect(Collectors.toUnmodifiableMap(
                            Map.Entry::getKey,
                            Map.Entry::getValue
                    ));

    /**演员中可用的积木类别*/
    public static final Map<String, BlockDefinition> ACTOR_CALLS=
            Stream.of(
                            Control.CALLS,
                            Operators.CALLS,
                            Actors.CALLS,
                            Events.CALLS,
                            Vectors.CALLS,
                            Lights.FOG_CALLS,
                            Animations.CALLS,
                            Transform.CALLS,
                            Sensing.CALLS,
                            Materials.CALLS
                    )
                    .flatMap(map -> map.entrySet().stream())
                    .collect(Collectors.toUnmodifiableMap(
                            Map.Entry::getKey,
                            Map.Entry::getValue
                    ));

    /**当前对象声明的变量*/
    private final Map<String, DataType> variables = new HashMap<>();

    /**Play的全局变量*/
    private final Map<String, DataType> globals;

    private final String sceneClassName;
    private final boolean actor;
    private boolean boundary;
    private boolean light;
    private Functions shared = new Functions();
    private Functions local = new Functions();
    private boolean inFunction;
    private boolean globalBody;
    // 编辑器可在方法及语句前标记来源，运行时生成的源码不带标记
    private java.util.function.Function<ParserRuleContext,String> marker = node -> "";

    public void functions(Functions shared, Functions local, boolean boundary, boolean light){
        this.shared=shared;
        this.local=local;
        this.boundary=boundary;
        this.light=light;
    }

    private String methods(ACTParser.DeclarationContext declaration, Functions globals,
                           Map<String,ACTParser.LibraryContext> libraries){
        shared=globals;
        local.collect(declaration, libraries, Functions::fail);
        local.checkAgainst(shared, Functions::fail);
        var result=new StringJoiner("\n");
        if (!actor) appendMethods(result, shared, true);
        appendMethods(result, local, false);
        return result.toString();
    }

    private void appendMethods(StringJoiner result, Functions methods, boolean global){
        for (String name: methods.names()){
            for (var fn: methods.named(name)){
                result.add(translateFunction(fn, global));
            }
        }
    }

    private static String functionName(String name, boolean global){
        return (global ? "act$global$" : "act$private$")+name;
    }

    private static String localName(String name){
        return "act$local$"+name;
    }

    private static String javaType(ACTParser.DataTypeContext type){
        return type==null ? "void" : DataType.fromName(type.getText()).javaType().getCanonicalName();
    }

    public String translateFunction(ACTParser.FunctionDeclarationContext fn, boolean global){
        var parameters=fn.parameter().stream()
                .map(p -> javaType(p.dataType())+" "+localName(p.IDENTIFIER().getText()))
                .collect(Collectors.joining(", "));
        inFunction=true;
        globalBody=global;
        try {
            return marker.apply(fn)+"%s %s %s(%s) %s".formatted(global ? "public" : "private",
                    javaType(fn.dataType()),functionName(fn.IDENTIFIER().getText(),global),
                    parameters,visit(fn.block()));
        } finally {
            inFunction=false;
            globalBody=false;
        }
    }

    private String customCall(ACTParser.CallContext ctx){
        String name=ctx.name.getText();
        boolean global=globalBody || local.named(name).isEmpty();
        if (global && shared.named(name).isEmpty()) return null;
        String target=global && actor ? "(("+sceneClassName+")scene())." : "this.";
        String args=getArguments(ctx).stream().map(this::translateExpression)
                .map(Expression::code).collect(Collectors.joining(", "));
        return target+functionName(name,global)+"("+args+")";
    }

    @Override
    public String visitLocalDeclaration(ACTParser.LocalDeclarationContext ctx){
        if (!inFunction) throw new IllegalArgumentException("局部声明仅可用于函数");
        String init=ctx.expression()==null ? "" : " = "+translateExpression(ctx.expression()).code();
        return javaType(ctx.dataType())+" "+localName(ctx.IDENTIFIER().getText())+init+";";
    }

    @Override
    public String visitReturnStatement(ACTParser.ReturnStatementContext ctx){
        if (!inFunction) throw new IllegalArgumentException("return 仅可用于函数");
        return ctx.expression()==null ? "return;" : "return "+translateExpression(ctx.expression()).code()+";";
    }

    private Translator(
            Map<String, DataType> globals,
            String sceneClassName,
            boolean actor
    ){
        this.globals=globals;
        this.sceneClassName=sceneClassName;
        this.actor=actor;
    }

    private Translator(){
        this(Map.of(), null, false);
    }

    public static Translator forAnalysis(Map<String, DataType> globals){
        return forAnalysis(globals, true);
    }

    public static Translator forAnalysis(Map<String, DataType> globals, boolean actor){
        return new Translator(globals, SCENE_CLASS_NAME, actor);
    }

    public void declareForAnalysis(ACTParser.VariableDeclarationContext declaration){
        translateVariables(List.of(declaration), false);
    }

    private String requireType(
            DataType expected,
            Expression expression,
            String context
    ){
        if (!inFunction && expression.type()!=null && expression.type()!=expected){
            throw new IllegalArgumentException(
                    context+"类型不匹配: "
                        +"需要 "+expected
                        +", 实际"+expression.type()
            );
        }

        return expression.code();
    }

    private String translateVariables(
            List<ACTParser.VariableDeclarationContext> declarations,
            boolean shared
    ){
        StringJoiner result = new StringJoiner("\n");

        for (var declaration: declarations){
            String name = declaration.IDENTIFIER().getText();

            if (variables.containsKey(name)
            || globals.containsKey(name)){
                throw new IllegalArgumentException("重复声明变量: "+name);
            }

            DataType type=DataType.fromName(
                declaration.dataType().getText()
            );

            String value = declaration.initializer()==null
                    ? type.defaultValue()
                    : requireType(
                            type,
                    translateConstant(declaration.initializer()),
                    "变量 "+name+" 的初始值"
            );

            variables.put(name, type);

            result.add("%s%s %s = %s;".formatted(
                    shared ? "" : "private ",
                    type.javaType().getCanonicalName(),
                    variableName(name),
                    value
            ));
        }

        return result.toString();
    }

    private Expression translateConstant(ACTParser.InitializerContext initializer){
        if (initializer.scalar!=null){
            return translateLiteral(initializer.scalar);
        }

        var constructor=Vectors.CALLS.get("vec3");
        var components=initializer.components.stream()
                .map(this::translateLiteral)
                .toList();
        return new Expression(
                constructor.returnType(),
                generateBlock(constructor, components, List.of())
        );
    }

    private static String variableName(String name){
        return "act$"+name;
    }

    private Expression resolveVariable(String name){
        if (inFunction) return new Expression(null, localName(name));
        DataType type = variables.get(name);

        if (type!=null){
            return new Expression(
                    type,
                    "this."+variableName(name)
            );
        }

        type=globals.get(name);

        if (type!=null){
            return new Expression(
                    type,
                    "((%s)scene()).%s".formatted(
                            sceneClassName,
                            variableName(name)
                    )
            );
        }

        throw new IllegalArgumentException("未声明的变量: "+name);
    }

    private static boolean isDirect(ParserRuleContext ctx){
        for (var parent=ctx;
             parent!=null;
             parent=parent.getParent()){

            if (parent instanceof ACTParser.OnStepContext || parent instanceof ACTParser.FunctionDeclarationContext){
                return true;
            }
        }

        return false;
    }

    private Expression translateLiteral(
            ACTParser.LiteralContext ctx
    ){
        String text = ctx.getText();

        if (ctx.INTEGER()!=null){
            return new Expression(
                    DataType.INT,
                    Integer.toString(Integer.parseInt(text))
            );
        }

        if (ctx.DECIMAL()!=null){
            double value = Double.parseDouble(text);

            if (!Double.isFinite(value)){
                throw new IllegalArgumentException(
                        "非法的浮点数: "+text
                );
            }

            return new Expression(
                    DataType.DOUBLE,
                    Double.toString(value)
            );
        }

        if (ctx.BOOLEAN()!=null){
            return new Expression(
                    DataType.BOOLEAN,
                    text
            );
        }

        if (ctx.STRING()!=null){
            return new Expression(
                    DataType.STRING,
                    text
            );
        }

        throw new IllegalArgumentException(
                "非法的字面量: "+text
        );
    }

    /** 翻译表达式并确定其数据类型 */
    public Expression translateExpression(
            ACTParser.ExpressionContext ctx
    ){
        return switch (ctx){
            case ACTParser.LiteralExpressionContext expression ->
                    translateLiteral(expression.literal());

            case ACTParser.VariableExpressionContext expression ->
                    resolveVariable(
                            expression.IDENTIFIER().getText()
                    );

            case ACTParser.ParenthesizedExpressionContext expression ->
                    translateExpression(expression.expression());

            case ACTParser.BinaryExpressionContext expression ->
                    translateOperator(
                            expression.op.getText(),
                            List.of(
                                    translateExpression(expression.expression(0)),
                                    translateExpression(expression.expression(1))
                            )
                    );

            case ACTParser.NotExpressionContext expression ->
                    translateOperator(
                            "!",
                            List.of(
                                    translateExpression(expression.expression())
                            )
                    );

            case ACTParser.CallExpressionContext expression ->
                    translateCallExpression(expression.call());

            default -> throw new UnsupportedOperationException(
                    "尚未支持的表达式: "+ctx.getText()
            );
        };
    }

    private Expression translateCallExpression(
            ACTParser.CallContext ctx
    ){
        String custom=customCall(ctx);
        if (custom!=null) return new Expression(null, custom);
        var definition = getDefinition(ctx);

        if (!definition.isExpression()){
            throw new IllegalArgumentException(
                    "积木不具有返回值: "
                            +ctx.name.getText()
            );
        }

        return new Expression(
                definition.returnType(),
                translateBlock(
                        definition,
                        getArguments(ctx),
                        List.of()
                )
        );
    }

    /** 校验参数并翻译积木 */
    private String translateBlock(
            BlockDefinition definition,
            List<ACTParser.ExpressionContext> arguments,
            List<ACTParser.BlockContext> blocks
    ){
        return generateBlock(
                definition,
                arguments.stream()
                        .map(this::translateExpression)
                        .toList(),
                blocks.stream()
                        .map(this::visit)
                        .toList()
        );
    }

    private String generateBlock(
            BlockDefinition definition,
            List<Expression> arguments,
            List<String> blocks
    ){
        var args=validateArguments(definition, arguments);

        String code=definition.generator().apply(args, blocks);

        return definition.isExpression()
                ? code
                : "defer(() -> %s)".formatted(code);
    }

    private List<String> validateArguments(
            BlockDefinition definition,
            List<Expression> arguments
    ){
        var types=definition.parameterTypes();

        if (arguments.size()!=types.size()){
            throw new IllegalArgumentException(
                    "参数数量不匹配: 需要 "+types.size()
                            +" 个，实际 "+arguments.size()+" 个"
            );
        }

        List<String> args=new java.util.ArrayList<>();

        for (int i=0;i<types.size();i++){
            args.add(requireType(
                    types.get(i),
                    arguments.get(i),
                    "第 "+(i+1)+" 个参数"
            ));
        }

        if (compilation != null
                && definition.compileHook() != null) {

            definition.compileHook().collect(
                    compilation,
                    ownerType,
                    args
            );
        }

        return args;
    }

    private BlockDefinition getDefinition(
            ACTParser.CallContext ctx
    ) {
        String name = ctx.name.getText();
        int arity = getArguments(ctx).size();

        var definition = (actor ? ACTOR_CALLS : SCENE_CALLS)
                .get(name);

        if (actor) {
            var overload = Animations.OVERLOADS.getOrDefault(name, Sensing.ACTOR_OVERLOADS.get(name));

            if (overload != null) {
                definition = overload.getOrDefault(
                        arity,
                        definition
                );
            }
        }

        if (boundary) {

            if (name.equals("setModel")) {
                throw new IllegalArgumentException(
                        "Boundary不能设置模型"
                );
            }

            var overloads = Boundaries.CALLS.get(name);

            if (overloads != null) {
                definition = overloads.get(arity);

                if (definition == null) {
                    throw new IllegalArgumentException(
                            "积木 " + name
                                    + " 不支持 " + arity
                                    + " 个参数，可用参数数量: "
                                    + overloads.keySet()
                    );
                }
            }
        }

        if (light) {
            definition = Lights.LIGHT_CALLS.getOrDefault(
                    name,
                    definition
            );
        }

        if (definition == null) {
            throw new UnsupportedOperationException(
                    "尚未实现或不可用的积木: " + name
            );
        }

        if (!actor && (definition==Actors.DESTROY || definition==Actors.SET_MODEL)){
            throw new IllegalArgumentException(name+"() 只能在角色中使用");
        }

        if (definition == Control.WAIT
                || definition == Control.WAIT_UNTIL) {

            if (inFunction) throw new IllegalArgumentException("函数中不能使用等待积木: "+name);
            for (var parent = ctx.getParent();
                 parent != null;
                 parent = parent.getParent()) {

                if (parent instanceof ACTParser.OnStepContext) {
                    throw new IllegalArgumentException(
                            "onStep中不能使用等待积木: " + name
                    );
                }
            }
        }

        return definition;
    }

    private List<ACTParser.ExpressionContext> getArguments(
            ACTParser.CallContext ctx
    ){
        return ctx.arguments()==null
                ? List.of()
                : ctx.arguments().expression();
    }

    public record SceneSource(
            JavaSource source,
            Map<String, DataType> globals,
            Functions functions
    ){
        public SceneSource(JavaSource source, Map<String, DataType> globals){
            this(source,globals,new Functions());
        }
    }

    /** 将场景ACT翻译为Java代码 */
    public static SceneSource translateScene(String source) {
        return translateScene(source, null);
    }

    public static SceneSource translateScene(
            String source,
            CollisionCompile.Builder compilation
    ) {
        var tree = ScriptParser.parseFile("scene.act", source);
        var globals = new Functions();
        globals.collect(tree, Map.of(), Functions::fail);
        return translateScene(tree, compilation, globals, Map.of(), node -> "");
    }

    public static SceneSource translateScene(ACTParser.ActContext tree, CollisionCompile.Builder compilation,
                                      Functions globals, Map<String,ACTParser.LibraryContext> libraries,
                                      java.util.function.Function<ParserRuleContext,String> marker) {

        if (!(tree.declaration()
                instanceof ACTParser.SceneDeclarationContext declaration)) {

            throw new IllegalArgumentException(
                    "scene.act必须声明为scene"
            );
        }

        var translator = new Translator();
        translator.marker=marker;

        translator.compilation = compilation;

        String fields = translator.translateVariables(
                declaration.variableDeclaration(),
                true
        );

        String methods = translator.methods(declaration,globals,libraries);
        String events = Events.generate(
                declaration.event(),
                translator
        );

        var javaSource = ClassGenerator.generate(
                SCENE_CLASS_NAME,
                Scene.class,
                generateImports(),
                fields + "\n" + methods + "\n" + events
        );

        return new SceneSource(
                javaSource,
                Map.copyOf(translator.variables), globals
        );
    }

    /** 将Actor ACT翻译为Java代码 */
    public static JavaSource translateActor(
            String source,
            int index,
            SceneSource scene
    ) {
        return translateActor(
                source,
                index,
                scene,
                null,
                null
        );
    }

    public static JavaSource translateActor(
            String source,
            int index,
            SceneSource scene,
            String ownerType,
            CollisionCompile.Builder compilation
    ) {
        var tree=ScriptParser.parse(source);
        if (!tree.functionDeclaration().isEmpty() || !tree.libraryImport().isEmpty()){
            throw new IllegalArgumentException("包含全局声明的 Actor 必须通过 Compiler.compile(play) 整体编译");
        }
        return translateActor(tree,index,scene,ownerType,compilation,Map.of(),node -> "");
    }

    public static JavaSource translateActor(ACTParser.ActContext tree, int index, SceneSource scene,
                                     String ownerType, CollisionCompile.Builder compilation,
                                     Map<String,ACTParser.LibraryContext> libraries,
                                     java.util.function.Function<ParserRuleContext,String> marker) {
        if (tree.declaration()==null) throw new IllegalArgumentException("角色文件不能声明 lib");

        if (index < 0) {
            throw new IllegalArgumentException(
                    "非法的Actor索引: " + index
            );
        }

        var translator = new Translator(
                scene.globals(),
                scene.source().className(),
                true
        );

        translator.marker=marker;
        translator.ownerType = ownerType;
        translator.compilation = compilation;

        List<ACTParser.VariableDeclarationContext> variables;
        List<ACTParser.EventContext> events;

        ACTParser.BoundaryOptionsContext options = null;

        Class<? extends DtActor> parent;

        switch (tree.declaration()) {

            case ACTParser.ActorDeclarationContext declaration -> {

                parent = DtActor.class;

                variables = declaration.variableDeclaration();
                events = declaration.event();
            }

            case ACTParser.BoundaryDeclarationContext declaration -> {

                parent = Boundary.class;

                translator.boundary = true;

                variables = declaration.variableDeclaration();
                events = declaration.event();

                options = declaration.boundaryOptions();
            }

            case ACTParser.LightDeclarationContext declaration -> {

                parent = Light.class;

                translator.light = true;

                variables = declaration.variableDeclaration();
                events = declaration.event();
            }

            default -> throw new IllegalArgumentException(
                    "声明不合法"
            );
        }

        String fields = translator.translateVariables(
                variables,
                false
        );

        String methods = translator.methods(tree.declaration(),scene.functions(),libraries);
        String eventCode = Events.generate(
                events,
                translator
        );

        String className = actorClassName(index);
        String body = fields + "\n" + methods + "\n" + eventCode;

        if (options != null) {

            return ClassGenerator.generate(
                    className,
                    parent,
                    generateImports(),
                    body,
                    boundaryConstructor(className, options)
            );
        }

        return ClassGenerator.generate(
                className,
                parent,
                generateImports(),
                body
        );
    }

    private static String boundaryConstructor(
            String className,
            ACTParser.BoundaryOptionsContext options
    ) {
        var edgeType = Boundary.EdgeType.valueOf(
                options.edgeType.getText()
        );

        var appearanceType = Boundary.AppearanceType.valueOf(
                options.appearanceType.getText()
        );

        var collisionType = Boundary.CollisionType.valueOf(
                options.collisionType.getText()
        );

        return """
            public %s(
                    org.joml.Vector3d position,
                    org.joml.Quaterniond rotation
            ) {
                super(
                        position,
                        rotation,
                        %s.%s,
                        %s.%s,
                        %s.%s,
                        0.1,
                        1.0
                );
            }
            """.formatted(
                className,

                Boundary.EdgeType.class.getCanonicalName(),
                edgeType.name(),

                Boundary.AppearanceType.class.getCanonicalName(),
                appearanceType.name(),

                Boundary.CollisionType.class.getCanonicalName(),
                collisionType.name()
        );
    }

    private Expression translateOperator(
            String operator,
            List<Expression> arguments
    ){
        if (inFunction || arguments.stream().anyMatch(arg -> arg.type()==null)){
            return new Expression(null, Operators.deferred(operator,
                    arguments.stream().map(Expression::code).toList()));
        }
        var types = arguments.stream()
                .map(Expression::type)
                .toList();

        var definitions = Operators.OPERATORS.get(operator);

        if (definitions!=null){
            for (var definition: definitions){
                if (definition.parameterTypes().equals(types)){
                    return new Expression(
                            definition.returnType(),
                            generateBlock(
                                    definition,
                                    arguments,
                                    List.of()
                            )
                    );
                }
            }
        }

        throw new IllegalArgumentException(
                "运算符 "+operator+" 不支持参数类型: "+types
        );
    }

    private String translateStatement(
            ParserRuleContext ctx,
            BlockDefinition definition,
            List<ACTParser.ExpressionContext> arguments,
            List<ACTParser.BlockContext> blocks
    ){
        if (!isDirect(ctx)){
            return translateBlock(definition, arguments, blocks);
        }

        var args=validateArguments(
                definition,
                arguments.stream()
                        .map(this::translateExpression)
                        .toList()
        );

        var bodies=blocks.stream()
                .map(this::visit)
                .toList();

        return generateDirectBlock(
                definition,
                args,
                bodies,
                ctx.getStart().getTokenIndex()
        );
    }

    private String generateDirectBlock(
            BlockDefinition definition,
            List<String> args,
            List<String> blocks,
            int index
    ){
        if (definition==Control.IF){
            return "if (%s) %s%s".formatted(
                    args.getFirst(),
                    blocks.getFirst(),
                    blocks.size()>1
                            ? " else "+blocks.get(1)
                            : ""
            );
        }

        if (definition==Control.REPEAT){
            String i="act$i$"+index;
            String n="act$n$"+index;

            return """
                for (int %s=0, %s=Math.max(0, %s); %s<%s; %s++){
                    %s
                }
                """.formatted(
                    i, n, args.getFirst(),
                    i, n, i,
                    blocks.getFirst()
            );
        }

        if (definition==Control.REPEAT_UNTIL){
            return """
                for (;;){
                    if (%s) break;
                    %s
                }
                """.formatted(
                    args.getFirst(),
                    blocks.getFirst()
            );
        }

        if (definition.directGenerator()==null){
            throw new IllegalArgumentException(
                    "这不是瞬时执行积木"
            );
        }

        return definition.directGenerator().apply(args, blocks)+";";
    }

    private static List<String> generateImports(){
        return List.of(
                "import static "+Actions.class.getName()+".*;",
                "import static "+DeferredAction.class.getName()+".*;",
                "import static "+ ActSequence.class.getName()+".*;",
                "import static "+ LoopAction.class.getName()+".*;",
                "import static "+ WaitAction.class.getName()+".*;",
                "import static "+StepAction.class.getName()+".*;"
        );
    }

    // 事件

    @Override
    public String visitOnStart(ACTParser.OnStartContext ctx){
        return Events.onStart(ctx, this);
    }

    @Override
    public String visitOnKeyPressed(ACTParser.OnKeyPressedContext ctx){
        return Events.onKeyPressed(ctx, this);
    }

    @Override
    public String visitOnKeyReleased(ACTParser.OnKeyReleasedContext ctx){return Events.onKeyReleased(ctx,this);}

    @Override
    public String visitOnReceive(ACTParser.OnReceiveContext ctx){
        return marker.apply(ctx)+Events.onReceive(ctx, this);
    }

    @Override
    public String visitOnStep(ACTParser.OnStepContext ctx){
        return Events.onStep(ctx, this);
    }

    // 控制

    @Override
    public String visitRepeat(ACTParser.RepeatContext ctx){
        return translateStatement(
                ctx,
                Control.REPEAT,
                List.of(ctx.expression()),
                List.of(ctx.block())
        );
    }

    @Override
    public String visitRepeatUntil(
            ACTParser.RepeatUntilContext ctx
    ){
        return translateStatement(
                ctx,
                Control.REPEAT_UNTIL,
                List.of(ctx.expression()),
                List.of(ctx.block())
        );
    }

    @Override
    public String visitCondition(
            ACTParser.ConditionContext ctx
    ){
        return translateStatement(
                ctx,
                Control.IF,
                List.of(ctx.expression()),
                ctx.block()
        );
    }

    // 代码块

    @Override
    public String visitBlock(ACTParser.BlockContext ctx){
        if (isDirect(ctx)){
            return ctx.statement()
                    .stream()
                    .map(statement -> marker.apply(statement)+visit(statement))
                    .collect(Collectors.joining(
                            "\n", "{\n", "\n}"
                    ));
        }

        return ctx.statement()
                .stream()
                .map(statement -> marker.apply(statement)+visit(statement))
                .collect(Collectors.joining(
                        ",", "actSequence(", ")"
                ));
    }

    // 普通积木调用

    @Override
    public String visitCallStatement(ACTParser.CallStatementContext ctx){
        return visit(ctx.call());
    }

    @Override
    public String visitCall(ACTParser.CallContext ctx){
        String custom=customCall(ctx);
        if (custom!=null) return isDirect(ctx) ? custom+";" : "run(() -> "+custom+")";
        var definition=getDefinition(ctx);

        if (definition.isExpression()){
            throw new IllegalArgumentException(
                    "表达式积木不能作为独立语句: "
                            +ctx.name.getText()
            );
        }

        return translateStatement(
                ctx,
                definition,
                getArguments(ctx),
                List.of()
        );
    }

    @Override
    public String visitAssignment(
            ACTParser.AssignmentContext ctx
    ){
        String name = ctx.IDENTIFIER().getText();

        Expression variable = resolveVariable(name);

        String value = requireType(
                variable.type(),
                translateExpression(ctx.expression()),
                "变量 "+name+" 的赋值"
        );

        if (isDirect(ctx)){
            return "%s = %s;".formatted(
                    variable.code(),
                    value
            );
        }

        return "run(()->{ %s = %s; })".formatted(
                variable.code(),
                value
        );
    }
}
