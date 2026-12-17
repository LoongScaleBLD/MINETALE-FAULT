package cn.jehorstudio.minetale.kernel.engine.act.compile;

import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTParser.ActContext;
import cn.jehorstudio.minetale.kernel.battle.act.parser.ACTParser.LibraryContext;
import cn.jehorstudio.minetale.kernel.engine.act.Functions;
import cn.jehorstudio.minetale.kernel.engine.act.ScriptParser;
import cn.jehorstudio.minetale.kernel.engine.act.Translator;
import cn.jehorstudio.minetale.kernel.engine.actor.DtActor;
import cn.jehorstudio.minetale.kernel.engine.actor.Scene;
import cn.jehorstudio.minetale.kernel.engine.actor.collision.CollisionCompile;
import cn.jehorstudio.minetale.kernel.engine.play.CompiledPlay;
import cn.jehorstudio.minetale.kernel.engine.play.Play;
import cn.jehorstudio.minetale.kernel.engine.play.TextureAtlas;
import org.eclipse.jdt.core.compiler.CharOperation;
import org.eclipse.jdt.internal.compiler.DefaultErrorHandlingPolicies;
import org.eclipse.jdt.internal.compiler.batch.CompilationUnit;
import org.eclipse.jdt.internal.compiler.env.ICompilationUnit;
import org.eclipse.jdt.internal.compiler.impl.CompilerOptions;
import org.eclipse.jdt.internal.compiler.problem.DefaultProblemFactory;

import java.util.*;

public final class Compiler {

    public static CompiledPlay compile(Play play) {
        var scene = ScriptParser.parseFile("scene.act", play.scene());
        var libraries = parseLibraries(play.libraries());
        var globals = new Functions();
        globals.collect(scene, libraries, Functions::fail);

        Map<String, ActContext> actors = new LinkedHashMap<>();
        play.actors().forEach((name, source) -> {
            var tree = ScriptParser.parseFile(name + ".act", source);
            globals.collect(tree, libraries, Functions::fail);
            actors.put(name, tree);
        });

        var collision = new CollisionCompile.Builder();
        var sceneTranslation = Translator.translateScene(scene, collision, globals, libraries, node -> "");
        var sceneSource = sceneTranslation.source();
        Map<String, String> sources = new HashMap<>();
        Map<String, String> actorNames = new HashMap<>();
        sources.put(sceneSource.className(), sceneSource.source());

        int index = 0;
        for (var entry : actors.entrySet()) {
            var source = Translator.translateActor(entry.getValue(), index++, sceneTranslation,
                    entry.getKey(), collision, libraries, node -> "");
            sources.put(source.className(), source.source());
            actorNames.put(entry.getKey(), source.className());
        }

        var plan = collision.build(actors.keySet());
        var loader = new CompiledClassLoader(compile(sources));
        try {
            var sceneClass = loader.loadClass(sceneSource.className()).asSubclass(Scene.class);
            Map<String, Class<? extends DtActor>> actorClasses = new HashMap<>();
            for (var entry : actorNames.entrySet()) {
                actorClasses.put(entry.getKey(), loader.loadClass(entry.getValue()).asSubclass(DtActor.class));
            }
            return new CompiledPlay(sceneClass, Map.copyOf(actorClasses), plan,
                    TextureAtlas.compile(collision.renderModels()));
        } catch (ClassNotFoundException error) {
            throw new IllegalStateException("无法加载Play编译结果", error);
        }
    }

    private static Map<String, LibraryContext> parseLibraries(Map<String, String> sources) {
        Map<String, LibraryContext> libraries = new HashMap<>();
        sources.forEach((name, source) -> {
            var library = ScriptParser.parseFile(name + ".act", source).library();
            if (library == null) throw new IllegalArgumentException(name + ".act 必须声明为 lib");
            Functions.checkLibrary(library, Functions::fail);
            libraries.put(name, library);
        });
        return libraries;
    }

    /** 将Java源码编译为字节码 */
    public static Map<String, byte[]> compile(
            Map<String, String> sources
    ){
        List<String> errors=new ArrayList<>();
        var classes=compile(sources, problem -> errors.add(
                problem.file()+":"+problem.line()+" "+problem.message()), true);
        if (!errors.isEmpty()){
            throw new IllegalArgumentException("Java编译失败:\n"+String.join("\n", errors));
        }
        return classes;
    }

    public record Problem(String file, int line, String message){}

    /** 编辑器复用 ECJ 的语义检查，跳过字节码生成及类加载 */
    public static void check(Map<String,String> sources, java.util.function.Consumer<Problem> report){
        compile(sources, report, false);
    }

    private static Map<String, byte[]> compile(Map<String,String> sources,
                                               java.util.function.Consumer<Problem> report,
                                               boolean generate){
        Map<String, ICompilationUnit> units=new HashMap<>();

        sources.forEach((name, source) -> {
            units.put(name, new CompilationUnit(
                    source.toCharArray(),
                    name.replace('.', '/')+".java",
                    "UTF-8"
            ));
        });

        var environment = new CompilerEnvironment(
                Compiler.class.getClassLoader(),
                units
        );

        var options = new CompilerOptions(Map.of(
                CompilerOptions.OPTION_Source,
                CompilerOptions.VERSION_21,

                CompilerOptions.OPTION_Compliance,
                CompilerOptions.VERSION_21,

                CompilerOptions.OPTION_TargetPlatform,
                CompilerOptions.VERSION_21,

                CompilerOptions.OPTION_LineNumberAttribute,
                CompilerOptions.GENERATE,

                CompilerOptions.OPTION_SourceFileAttribute,
                CompilerOptions.GENERATE
        ));

        Map<String, byte[]> classes=new HashMap<>();
        options.generateClassFiles=generate;

        var compiler = new org.eclipse.jdt.internal.compiler.Compiler(
                environment,
                DefaultErrorHandlingPolicies.proceedWithAllProblems(),
                options,
                result -> {
                    if (result.hasErrors()){
                        for (var problem: result.getErrors()){
                            report.accept(new Problem(new String(problem.getOriginatingFileName()),
                                    problem.getSourceLineNumber(),problem.getMessage()));
                        }
                        return;
                    }

                    for (var file: result.getClassFiles()){
                        String name = new String(
                                CharOperation.concatWith(
                                        file.getCompoundName(), '.'
                                )
                        );

                        classes.put(name, file.getBytes());
                    }
                },
                new DefaultProblemFactory(Locale.getDefault())
        );

        try {
            compiler.compile(
                    units.values().toArray(ICompilationUnit[]::new)
            );
        } finally {
            environment.cleanup();
        }

        return Map.copyOf(classes);
    }
}