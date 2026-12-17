package cn.jehorstudio.minetale.processor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;
import java.io.IOException;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map;

@SupportedAnnotationTypes("*")
public final class SubscriptionProcessor extends AbstractProcessor {
    private static final String MARKER = "cn.jehorstudio.minetale.kernel.contract.EventSubscriber";
    private static final String SUBSCRIBE = "org.greenrobot.eventbus.Subscribe";
    private static final String GENERATED = "cn.jehorstudio.minetale.kernel.event.GeneratedSubscribers";
    private final Map<String, TypeElement> subscribers = new TreeMap<>();
    private boolean generated;
    private boolean failed;

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        if (round.processingOver() || round.errorRaised() || failed) return false;
        if (processingEnv.getElementUtils().getTypeElement(MARKER) == null) return false;
        for (var root : round.getRootElements()) collect(root);
        if (!failed && !generated) {
            generated = true;
            generate();
        }
        return false;
    }

    private void collect(Element element) {
        if (element instanceof TypeElement type && annotated(type, MARKER)) {
            if (generated) {
                error(type, "订阅列表生成后发现新的订阅类；订阅类必须来自输入源码");
            } else {
                validate(type);
            }
        }
        for (var child : element.getEnclosedElements()) {
            if (child instanceof TypeElement) collect(child);
        }
    }

    private void validate(TypeElement type) {
        if (type.getKind() != ElementKind.CLASS || type.getModifiers().contains(Modifier.ABSTRACT)
                || (type.getNestingKind() == NestingKind.MEMBER
                && !type.getModifiers().contains(Modifier.STATIC))) {
            error(type, "订阅类必须是可实例化的类；嵌套订阅类必须 static");
            return;
        }
        for (Element enclosing = type; enclosing instanceof TypeElement; enclosing = enclosing.getEnclosingElement()) {
            if (!enclosing.getModifiers().contains(Modifier.PUBLIC)) {
                error(type, "订阅类及其外层类必须 public");
                return;
            }
        }
        if (processingEnv.getElementUtils().getPackageOf(type).isUnnamed()) {
            error(type, "订阅类必须位于命名包中");
            return;
        }
        var constructor = ElementFilter.constructorsIn(type.getEnclosedElements()).stream()
                .filter(c -> c.getParameters().isEmpty() && c.getModifiers().contains(Modifier.PUBLIC))
                .findFirst();
        if (constructor.isEmpty()) {
            error(type, "订阅类必须具有 public 无参构造器");
            return;
        }
        for (var thrown : constructor.get().getThrownTypes()) {
            var types = processingEnv.getTypeUtils();
            var elements = processingEnv.getElementUtils();
            if (!types.isSubtype(thrown, elements.getTypeElement("java.lang.RuntimeException").asType())
                    && !types.isSubtype(thrown, elements.getTypeElement("java.lang.Error").asType())) {
                error(constructor.get(), "订阅类无参构造器不能声明受检异常");
            }
        }
        boolean found = false;
        for (ExecutableElement method : ElementFilter.methodsIn(processingEnv.getElementUtils().getAllMembers(type))) {
            if (!annotated(method, SUBSCRIBE)) continue;
            found = true;
            if (!method.getModifiers().contains(Modifier.PUBLIC)
                    || method.getModifiers().contains(Modifier.STATIC)
                    || method.getModifiers().contains(Modifier.ABSTRACT)
                    || method.getParameters().size() != 1) {
                error(method, "订阅方法必须 public、非 static、非 abstract，且只有一个事件参数");
            }
        }
        if (!found) error(type, "订阅类必须具有至少一个有效的 @Subscribe 方法");
        subscribers.put(type.getQualifiedName().toString(), type);
    }

    private boolean annotated(Element element, String annotationName) {
        return element.getAnnotationMirrors().stream()
                .anyMatch(a -> a.getAnnotationType().toString().equals(annotationName));
    }

    private void generate() {
        try (var writer = processingEnv.getFiler()
                .createSourceFile(GENERATED, subscribers.values().toArray(Element[]::new)).openWriter()) {
            writer.write("""
                    package cn.jehorstudio.minetale.kernel.event;

                    final class GeneratedSubscribers {
                        private GeneratedSubscribers() {}

                        static void registerAll(EventSystem events) {
                    """);
            for (String name : subscribers.keySet()) {
                writer.write("        events.registerSubscriber(new " + name + "());\n");
            }
            writer.write("    }\n}\n");
        } catch (IOException exception) {
            error(null, "无法生成订阅列表：" + exception.getMessage());
        }
    }

    private void error(Element element, String message) {
        failed = true;
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }
}
