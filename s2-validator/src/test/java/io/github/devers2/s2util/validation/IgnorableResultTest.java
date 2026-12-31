package io.github.devers2.s2util.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.ElementFilter;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 반환값을 쓰지 않아도 되는 validate() 에만 @CanIgnoreReturnValue 가 붙어 있는지 확인한다.
 * 이 표시는 클래스 파일에만 남아(RetentionPolicy.CLASS) 리플렉션으로 읽을 수 없으므로 컴파일러로 읽는다.
 */
class IgnorableResultTest {

    @Test
    @DisplayName("예외를 던지거나 처리기에 넘기는 validate 는 반환값을 쓰지 않아도 된다")
    void throwingStepsAreIgnorable() {
        var steps = readValidateMethods();

        for (String step : List.of("S2FieldStep.ValidateFieldStep", "S2RuleStep.ValidateRuleStep", "S2ConditionStep.ValidateConditionStep")) {
            assertEquals(4, steps.get(step).size(), step);
            assertFalse(steps.get(step).containsValue(false), step + " " + steps.get(step));
        }
        assertEquals(Map.of("validate()", true, "validate(java.util.Locale)", true), steps.get("S2RuleStep.LabeledCheckRuleStep"));
    }

    @Test
    @DisplayName("false 만 돌려주는 check(값) 의 validate 는 반환값을 써야 한다")
    void booleanCheckMustBeUsed() {
        assertEquals(Map.of("validate()", false), readValidateMethods().get("S2RuleStep.SimpleCheckRuleStep"));
    }

    @Test
    @DisplayName("표시와 실제 동작이 같다")
    void behaviorMatchesAnnotation() {
        var target = Map.of("name", "");
        var errors = new ArrayList<S2Validator.S2ValidationError>();

        assertThrows(S2ValidationException.class, () -> S2Validator.of(target).field("name", "이름").validate());
        assertThrows(S2ValidationException.class, () -> S2Validator.check("", "이름").rule(S2RuleType.REQUIRED).validate());
        S2Validator.of(target).field("name", "이름").validate(errors::add);
        assertEquals(1, errors.size());
        assertFalse(S2Validator.check("").rule(S2RuleType.REQUIRED).validate());
        assertFalse(S2Validator.of(target, false).field("name", "이름").validate());
    }

    /** 단계 인터페이스 → (validate 시그니처 → @CanIgnoreReturnValue 가 있는지). 물려받은 메서드도 포함한다. */
    private static Map<String, Map<String, Boolean>> readValidateMethods() {
        var result = new TreeMap<String, Map<String, Boolean>>();
        var types = List.of(S2FieldStep.ValidateFieldStep.class, S2RuleStep.ValidateRuleStep.class,
                S2ConditionStep.ValidateConditionStep.class, S2RuleStep.LabeledCheckRuleStep.class,
                S2RuleStep.SimpleCheckRuleStep.class);
        var task = ToolProvider.getSystemJavaCompiler().getTask(null, null, null,
                List.of("-proc:only", "-classpath", System.getProperty("java.class.path")), List.of(Object.class.getName()), null);
        task.setProcessors(List.of(new AbstractProcessor() {
            @Override
            public Set<String> getSupportedAnnotationTypes() {
                return Set.of("*");
            }

            @Override
            public SourceVersion getSupportedSourceVersion() {
                return SourceVersion.latest();
            }

            @Override
            public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
                var elements = processingEnv.getElementUtils();
                for (Class<?> type : types) {
                    var methods = new TreeMap<String, Boolean>();
                    for (ExecutableElement method : ElementFilter.methodsIn(elements.getAllMembers(elements.getTypeElement(type.getCanonicalName())))) {
                        if (method.getSimpleName().contentEquals("validate")) {
                            methods.put(method.toString(), method.getAnnotationMirrors().stream()
                                    .anyMatch(a -> a.getAnnotationType().toString().endsWith(".CanIgnoreReturnValue")));
                        }
                    }
                    result.put(type.getCanonicalName().substring(type.getPackageName().length() + 1), methods);
                }
                return false;
            }
        }));
        assertTrue(task.call());
        return result;
    }
}
