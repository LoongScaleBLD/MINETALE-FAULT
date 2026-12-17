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
import java.util.stream.Collectors;

@SupportedAnnotationTypes("*")
public final class EventContractProcessor extends AbstractProcessor {
    private static final String CONTRACT_PACKAGE = "cn.jehorstudio.minetale.kernel.contract";

    private enum ContractKind {
        EVENT("Event", "EVENTS", "事件"),
        CAPABILITY("Capability", "CAPABILITIES", "能力");

        final String annotationName;
        final String field;
        final String label;

        ContractKind(String name, String field, String label) {
            this.annotationName = name + "Contract";
            this.field = field;
            this.label = label;
        }

        String contract() { return CONTRACT_PACKAGE + "." + annotationName; }
        String indexName() { return annotationName + "Index"; }
    }

    private final Map<ContractKind, Map<String, Map<String, String>>> contracts = new java.util.EnumMap<>(ContractKind.class);
    private boolean failed;
    private boolean generated;

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        if (round.processingOver() || round.errorRaised() || failed) return false;

        for (var root : round.getRootElements()) collect(root);
        if (!failed && !generated) {
            generated = true;
            for (var kind : ContractKind.values()) {
                if (processingEnv.getElementUtils().getTypeElement(kind.contract()) != null) {
                    generateIndex(kind);
                }
            }
        }
        return false;
    }

    private void collect(Element element) {
        if (element instanceof TypeElement type) {
            for (var kind : ContractKind.values()) {
                if (type.getAnnotationMirrors().stream().anyMatch(annotation -> {
                    String name = annotation.getAnnotationType().toString();
                    return name.equals(kind.contract()) || name.equals(kind.contract() + ".List");
                })) {
                    collectContracts(type, kind);
                }
            }
        }
        for (var child : element.getEnclosedElements()) {
            if (child instanceof TypeElement) collect(child);
        }
    }

    private void collectContracts(TypeElement type, ContractKind kind) {
        if (generated) {
            error(type, kind.label + "索引生成后发现新的契约类型；契约类型必须来自输入源码");
            return;
        }
        if (kind == ContractKind.CAPABILITY ? type.getKind() != ElementKind.INTERFACE
                : ((type.getKind() != ElementKind.CLASS && type.getKind() != ElementKind.RECORD)
                || type.getModifiers().contains(Modifier.ABSTRACT))) {
            error(type, kind == ContractKind.CAPABILITY
                    ? "能力契约必须用于 interface" : "事件契约必须用于具体类或 record");
            return;
        }
        for (Element enclosing = type; enclosing instanceof TypeElement; enclosing = enclosing.getEnclosingElement()) {
            if (!enclosing.getModifiers().contains(Modifier.PUBLIC)) {
                error(type, kind.label + "类型及其外层类型必须公开，才能生成索引");
                return;
            }
        }
        var requirements = new TreeMap<String, String>();
        for (var annotation : type.getAnnotationMirrors()) {
            String name = annotation.getAnnotationType().toString();
            if (name.equals(kind.contract())) {
                collectContract(type, annotation, requirements, kind);
            } else if (name.equals(kind.contract() + ".List")) {
                var values = (java.util.List<?>) value(annotation, "value").getValue();
                for (var item : values) {
                    collectContract(type, (AnnotationMirror) ((AnnotationValue) item).getValue(), requirements, kind);
                }
            }
        }
        if (requirements.isEmpty()) error(type, kind.label + "类型必须直接声明 " + kind.annotationName);
        contracts.computeIfAbsent(kind, ignored -> new TreeMap<>()).put(type.getQualifiedName().toString(), requirements);
    }

    private void collectContract(TypeElement type, AnnotationMirror annotation, Map<String, String> requirements, ContractKind kind) {
        String side = ((VariableElement) value(annotation, "side").getValue()).getSimpleName().toString();
        String requirement = ((VariableElement) value(annotation, "requirement").getValue()).getSimpleName().toString();
        if (requirements.putIfAbsent(side, requirement) != null) {
            error(type, "重复" + kind.label + "要求：" + side);
        }
    }

    private AnnotationValue value(AnnotationMirror annotation, String name) {
        return processingEnv.getElementUtils().getElementValuesWithDefaults(annotation).entrySet().stream()
                .filter(entry -> entry.getKey().getSimpleName().contentEquals(name))
                .findFirst().orElseThrow().getValue();
    }

    private void error(Element element, String message) {
        failed = true;
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }

    private void generateIndex(ContractKind kind) {
        String entries = contracts.getOrDefault(kind, Map.of()).entrySet().stream().map(event -> {
            String requirements = event.getValue().entrySet().stream()
                    .map(entry -> "Map.entry(RuntimeSide." + entry.getKey() + ", Requirement." + entry.getValue() + ")")
                    .collect(Collectors.joining(", "));
            return "        Map.entry(" + event.getKey()
                    + ".class, Map.ofEntries(" + requirements + "))";
        }).collect(Collectors.joining(",\n"));
        try (var writer = processingEnv.getFiler().createSourceFile(CONTRACT_PACKAGE + "." + kind.indexName()).openWriter()) {
            writer.write("""
                    package %s;

                    import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;
                    import java.util.Map;

                    public final class %s {
                        private %s() {}

                        public static final Map<Class<?>, Map<RuntimeSide, Requirement>> %s = Map.ofEntries(
                    """.formatted(CONTRACT_PACKAGE, kind.indexName(), kind.indexName(), kind.field) + entries + "\n    );\n}\n");
        } catch (IOException exception) {
            error(null, "无法生成" + kind.label + "索引：" + exception.getMessage());
        }
    }
}
