package cn.jehorstudio.minetale.kernel.engine.act;

import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTLexer;
import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTParser.ActContext;
import org.antlr.v4.runtime.*;
import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTParser;

public final class ScriptParser {

    private static final BaseErrorListener ERROR_LISTENER=
            new BaseErrorListener(){
                @Override
                public void syntaxError(
                        Recognizer<?, ?> recognizer,
                        Object offendingSymbol,
                        int line,
                        int charPositionInLine,
                        String msg,
                        RecognitionException e
                ){
                    throw new IllegalArgumentException(
                            "ACT语法错误: "+line+":"
                                    +(charPositionInLine+1)
                                    +" "+msg, e
                    );
                }
            };

    public static ActContext parseFile(String file, String source) {
        try {
            return parse(source);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(file + ": " + ex.getMessage(), ex);
        }
    }

    public static ActContext parse(String source) {

        return parse(source, ERROR_LISTENER);
    }

    public static ActContext parse(String source, BaseErrorListener listener){
        var lexer = new ACTLexer(
                CharStreams.fromString(source)
        );

        lexer.removeErrorListeners();
        lexer.addErrorListener(listener);

        var tokens = new CommonTokenStream(lexer);

        var parser = new ACTParser(tokens);

        parser.removeErrorListeners();
        parser.addErrorListener(listener);

        return parser.act();
    }
}
