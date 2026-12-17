package cn.jehorstudio.minetale.kernel.engine.act.translation;

import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTParser;
import cn.jehorstudio.minetale.kernel.engine.act.BlockDefinition;
import cn.jehorstudio.minetale.kernel.engine.act.DataType;
import cn.jehorstudio.minetale.kernel.engine.act.Translator;
import cn.jehorstudio.minetale.kernel.engine.action.StepAction;
import cn.jehorstudio.minetale.kernel.lib.key.InputKey;

import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public final class Events {

    public static final BlockDefinition BROADCAST=BlockDefinition.instant(
            List.of(DataType.STRING),
            (args, blocks) ->
                    "scene().broadcast(%s)".formatted(args.getFirst())
    );

    public static final Map<String, BlockDefinition> CALLS=Map.of(
            "broadcast", BROADCAST
    );

    /** 生成完整的事件方法 */
    public static String generate(
            List<ACTParser.EventContext> events,
            Translator translator
    ){
        StringJoiner onStart = new StringJoiner("\n");
        StringJoiner onReceive = new StringJoiner("\n");
        StringJoiner onStep=new StringJoiner("\n");
        StringJoiner stepFields=new StringJoiner("\n");
        StringJoiner onKeyPressed=new StringJoiner("\n");
        StringJoiner onKeyReleased=new StringJoiner("\n");

        int stepIndex=0;

        for (var event: events){
            switch (event){
                case ACTParser.OnStartContext ctx ->
                        onStart.add(translator.visit(ctx));

                case ACTParser.OnReceiveContext ctx ->
                        onReceive.add(translator.visit(ctx));

                case ACTParser.OnStepContext ctx -> {
                    String field="act$step$"+stepIndex++;
                    stepFields.add(
                            "private final %s %s = %s;".formatted(
                                    StepAction.class.getName(),
                                    field,
                                    translator.visit(ctx)
                            )
                    );
                    onStep.add(
                            "scheduleEvent("+field+");"
                    );
                }

                case ACTParser.OnKeyPressedContext ctx ->
                        onKeyPressed.add(translator.visit(ctx));

                case ACTParser.OnKeyReleasedContext ctx ->
                        onKeyReleased.add(translator.visit(ctx));

                default -> throw new UnsupportedOperationException(
                        "尚未实现事件: "+event.getStart().getText()
                );
            }
        }

        StringBuilder result = new StringBuilder();

        if (stepFields.length()>0){
            result.append(stepFields).append('\n');
        }

        if (onStart.length()>0){
            result.append("""
                @Override
                public void onStart(){
                %s
                }
                """.formatted(
                    onStart.toString().indent(4).stripTrailing()
            ));
        }

        if (onReceive.length()>0){
            result.append("""
                @Override
                public void onReceive(String message){
                %s
                }
                """.formatted(
                    onReceive.toString().indent(4).stripTrailing()
            ));
        }

        if (onStep.length()>0){
            result.append("""
                @Override
                public void onStep(){
                %s
                }
                """.formatted(
                    onStep.toString().indent(4).stripTrailing()
            ));
        }

        if (onKeyPressed.length()>0){
            result.append("""
            @Override
            public void onKeyPressed(%s key){
            %s
            }
            """.formatted(
                    InputKey.class.getName(),
                    onKeyPressed.toString().indent(4).stripTrailing()
            ));
        }

        if (onKeyReleased.length()>0){
            result.append("""
            @Override
            public void onKeyReleased(%s key){
            %s
            }
            """.formatted(
                    InputKey.class.getName(),
                    onKeyReleased.toString().indent(4).stripTrailing()
            ));
        }

        return result.toString();
    }

    public static String onStart(
            ACTParser.OnStartContext ctx,
            Translator translator
    ){
        return "scheduleEvent(%s);".formatted(
                translator.visit(ctx.block())
        );
    }

    public static String onStep(
            ACTParser.OnStepContext ctx,
            Translator translator
    ){
        return "stepEvent(() -> %s)".formatted(
                translator.visit(ctx.block())
        );
    }

    private static String keyEvent(
            String literal,
            ACTParser.BlockContext block,
            Translator translator
    ){
        return """
            if (key == %s){
                scheduleEvent(%s);
            }
            """.formatted(
                Sensing.keyCode(literal),
                translator.visit(block)
        );
    }

    public static String onKeyPressed(
            ACTParser.OnKeyPressedContext ctx,
            Translator translator
    ){
        return keyEvent(
                ctx.STRING().getText(),
                ctx.block(),
                translator
        );
    }

    public static String onKeyReleased(
            ACTParser.OnKeyReleasedContext ctx,
            Translator translator
    ){
        return keyEvent(
                ctx.STRING().getText(),
                ctx.block(),
                translator
        );
    }

    public static String onReceive(
            ACTParser.OnReceiveContext ctx,
            Translator translator
    ){
        var expression = translator.translateExpression(
                ctx.expression()
        );

        if (expression.type()!=null && expression.type()!=DataType.STRING){
            throw new IllegalArgumentException(
                    "onReceive的参数必须为STRING"
            );
        }

        return """
                if (java.util.Objects.equals(message, (String) %s)){
                    scheduleEvent(%s);
                }
            """.formatted(
                expression.code(),
                translator.visit(ctx.block())
        );
    }
}