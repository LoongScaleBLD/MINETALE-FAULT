package cn.jehorstudio.minetale.processor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.tools.Diagnostic;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

@SupportedAnnotationTypes("*")
public final class CrossSideProcessor extends AbstractProcessor {
    private static final String CONTRACT = "cn.jehorstudio.minetale.kernel.contract.";
    private static final String SYNC = "cn.jehorstudio.minetale.kernel.sync.";
    private record Declaration(TypeElement type, Set<String> receivers) {}
    private final Map<String, Declaration> declarations = new TreeMap<>();
    private boolean generated;
    private boolean failed;

    @Override
    public SourceVersion getSupportedSourceVersion() { return SourceVersion.latestSupported(); }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        if (round.processingOver() || round.errorRaised() || failed) return false;
        for (Element root : round.getRootElements()) collect(root);
        if (!failed && !generated && processingEnv.getElementUtils().getTypeElement(CONTRACT + "CrossSide") != null) {
            generated = true;
            generate();
        }
        return false;
    }

    private void collect(Element element) {
        if (element instanceof TypeElement type) {
            for (AnnotationMirror annotation : type.getAnnotationMirrors()) {
                if (annotation.getAnnotationType().toString().equals(CONTRACT + "CrossSide")) {
                    declare(type, annotation);
                }
            }
        }
        for (Element child : element.getEnclosedElements()) {
            if (child instanceof TypeElement) collect(child);
        }
    }

    private void declare(TypeElement type, AnnotationMirror annotation) {
        if (generated) {
            error(type, "跨端目录生成后发现新的声明；跨端事件类型必须来自输入源码");
            return;
        }
        if (type.getKind() != ElementKind.RECORD || !type.getTypeParameters().isEmpty()) {
            error(type, "跨端事件必须用于非泛型 record");
            return;
        }
        if (processingEnv.getElementUtils().getPackageOf(type).isUnnamed()) {
            error(type, "跨端事件类型必须位于具名包中");
            return;
        }
        for (Element enclosing = type; enclosing instanceof TypeElement; enclosing = enclosing.getEnclosingElement()) {
            if (!enclosing.getModifiers().contains(Modifier.PUBLIC)) {
                error(type, "跨端事件类型及其外层类型必须公开");
                return;
            }
        }
        String id = (String) value(annotation, "value").getValue();
        if (!id.contains(":")) id = "minetale:" + id;
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            error(type, "非法跨端事件ID：" + id);
            return;
        }
        Set<String> receivers = new TreeSet<>();
        for (AnnotationMirror contract : type.getAnnotationMirrors()) {
            String name = contract.getAnnotationType().toString();
            if (name.equals(CONTRACT + "EventContract")) {
                addSide(type, contract, receivers);
            } else if (name.equals(CONTRACT + "EventContract.List")) {
                for (Object item : (java.util.List<?>) value(contract, "value").getValue()) {
                    addSide(type, (AnnotationMirror) ((AnnotationValue) item).getValue(), receivers);
                }
            }
        }
        if (receivers.isEmpty()) {
            error(type, "跨端事件必须直接声明 EventContract 接收端");
            return;
        }
        Declaration previous = declarations.putIfAbsent(id, new Declaration(type, receivers));
        if (previous != null) error(type, "重复跨端事件ID：" + id + "，已声明于 " + previous.type().getQualifiedName());
    }

    private void addSide(TypeElement type, AnnotationMirror contract, Set<String> receivers) {
        String side = ((VariableElement) value(contract, "side").getValue()).getSimpleName().toString();
        if (!receivers.add(side)) error(type, "重复跨端事件接收端：" + side);
    }

    private AnnotationValue value(AnnotationMirror annotation, String name) {
        return processingEnv.getElementUtils().getElementValuesWithDefaults(annotation).entrySet().stream()
                .filter(entry -> entry.getKey().getSimpleName().contentEquals(name))
                .findFirst().orElseThrow().getValue();
    }

    private void generate() {
        String entries = declarations.entrySet().stream().map(entry -> {
            String sides = entry.getValue().receivers().stream().map(side -> "RuntimeSide." + side)
                    .collect(Collectors.joining(", "));
            return "            new CrossSideEvents.Entry<>(new SendKey<>(\"" + entry.getKey() + "\", "
                    + entry.getValue().type().getQualifiedName() + ".class), Set.of(" + sides + "))";
        }).collect(Collectors.joining(",\n"));
        Element[] origins = declarations.values().stream().map(Declaration::type).toArray(Element[]::new);
        try (var writer = processingEnv.getFiler().createSourceFile(SYNC + "GeneratedCrossSideEvents", origins).openWriter()) {
            writer.write("""
                    package cn.jehorstudio.minetale.kernel.sync;

                    import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
                    import java.util.List;
                    import java.util.Set;

                    final class GeneratedCrossSideEvents {
                        private GeneratedCrossSideEvents() {}
                        static List<CrossSideEvents.Entry<?>> entries() {
                            return List.of(
                    """ + entries + "\n        );\n    }\n}\n");
        } catch (IOException exception) {
            error(null, "无法生成跨端事件目录：" + exception.getMessage());
        }
    }

    private void error(Element element, String message) {
        failed = true;
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }
}
