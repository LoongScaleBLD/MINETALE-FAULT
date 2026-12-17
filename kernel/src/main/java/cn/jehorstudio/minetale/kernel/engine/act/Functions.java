package cn.jehorstudio.minetale.kernel.engine.act;

import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTParser.*;
import cn.jehorstudio.minetale.kernel.engine.act.translation.*;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.*;
import java.util.function.BiConsumer;

public final class Functions {
    private final Map<String, List<FunctionDeclarationContext>> methods = new LinkedHashMap<>();
    private final Set<String> imported = new HashSet<>();

    public List<FunctionDeclarationContext> named(String name) {
        return methods.getOrDefault(name, List.of());
    }

    public Set<String> names() {
        return Collections.unmodifiableSet(methods.keySet());
    }

    public static void fail(Token at, String message) {
        throw new IllegalArgumentException("ACT 第 " + at.getLine() + " 行: " + message);
    }

    public static boolean reserved(String name) {
        return Translator.ACTOR_CALLS.containsKey(name) || Translator.SCENE_CALLS.containsKey(name)
                || Boundaries.CALLS.containsKey(name) || Lights.LIGHT_CALLS.containsKey(name)
                || Animations.OVERLOADS.containsKey(name) || Sensing.ACTOR_OVERLOADS.containsKey(name);
    }

    /** 库可能还没有导入者，先检查同步约束 */
    public static void checkLibrary(ParseTree node, BiConsumer<Token,String> error) {
        if (node instanceof FunctionDeclarationContext fn && fn.IDENTIFIER()!=null) {
            var id=fn.IDENTIFIER().getSymbol();
            if (reserved(id.getText())) error.accept(id, "函数与内置积木重名: "+id.getText());
        }
        if (node instanceof CallContext call && call.name != null) {
            String name=call.name.getText();
            var definition=Control.CALLS.get(name);
            if (definition==Control.WAIT || definition==Control.WAIT_UNTIL)
                error.accept(call.name, "函数中不能使用等待积木: "+name);
        }
        for (int i=0;i<node.getChildCount();i++) checkLibrary(node.getChild(i),error);
    }

    private void add(FunctionDeclarationContext fn, BiConsumer<Token,String> error) {
        if (fn.IDENTIFIER() == null) return;
        var id = fn.IDENTIFIER().getSymbol();
        if (reserved(id.getText())) {
            error.accept(id, "函数与内置积木重名: " + id.getText());
            return;
        }
        methods.computeIfAbsent(id.getText(), key -> new ArrayList<>()).add(fn);
    }

    /** 每次处理一个文件的一层声明; 同层重复导入报错，跨文件的全局导入只展开一次 */
    public void collect(ParserRuleContext scope, Map<String, LibraryContext> libraries,
                        BiConsumer<Token,String> error) {
        for (var fn : scope.getRuleContexts(FunctionDeclarationContext.class)) add(fn, error);
        Set<String> seen = new HashSet<>();
        for (var directive : scope.getRuleContexts(LibraryImportContext.class)) {
            if (directive.STRING() == null) continue;
            var token = directive.STRING().getSymbol();
            String literal = token.getText();
            if (!literal.startsWith("\"")) continue;
            String name = literal.substring(1, literal.length()-1);
            var library = libraries.get(name);
            if (!seen.add(name)) error.accept(token, "重复导入库: " + name);
            else if (library == null) error.accept(token, "找不到库: " + name);
            else if (imported.add(name)) {
                for (var fn : library.functionDeclaration()) add(fn, error);
            }
        }
    }

    public void checkAgainst(Functions globals, BiConsumer<Token,String> error) {
        for (var entry : methods.entrySet()) {
            var global = globals.named(entry.getKey());
            // 同源库使用同一个语法树节点，私有副本优先。
            if (!global.isEmpty() && !new HashSet<>(global).equals(new HashSet<>(entry.getValue()))) {
                error.accept(entry.getValue().getFirst().IDENTIFIER().getSymbol(),
                        "私有函数与全局函数重名: " + entry.getKey());
            }
        }
    }
}
