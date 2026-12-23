package io.github.devers2.validator.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.github.javaparser.ast.body.EnumConstantDeclaration;

import org.gradle.api.logging.Logging;
import org.junit.jupiter.api.Test;

/**
 * 플러그인은 s2-validator 에 의존하지 않아 규칙·연산자 이름을 따로 적어 둔다. s2-validator 에 추가하고 여기를 빠뜨리면 그 규칙이
 * 조용히 검사에서 빠지므로, 소스를 읽어 목록이 같은지 확인한다.
 */
public class RuleTypeSyncTest {

    private static final Path VALIDATION = Path.of("../s2-validator/src/main/java/io/github/devers2/s2util/validation");

    private static List<EnumConstantDeclaration> constants(String enumName) throws IOException {
        return new SourceModel(List.of(), Logging.getLogger(RuleTypeSyncTest.class)).parse(VALIDATION.resolve(enumName + ".java"))
                .findAll(EnumConstantDeclaration.class);
    }

    private static Set<String> names(List<EnumConstantDeclaration> constants) {
        return constants.stream().map(EnumConstantDeclaration::getNameAsString).collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void everyRuleTypeHasACriterionKind() throws IOException {
        assertEquals(names(constants("S2RuleType")), new TreeSet<>(CriterionCheck.RULE_CRITERIA.keySet()));
    }

    @Test
    void ruleTypesThatShowACriterionInTheMessageRequireOne() throws IOException {
        for (EnumConstantDeclaration rule : constants("S2RuleType")) {
            CriterionCheck.CriterionKind kind = CriterionCheck.RULE_CRITERIA.get(rule.getNameAsString());
            boolean optional = kind == CriterionCheck.CriterionKind.NONE || kind == CriterionCheck.CriterionKind.SWITCH;
            // 메시지에 기준값이 없지만 필요한 규칙은 이 셋뿐(S2Rule 생성자)
            boolean requires = rule.getArgument(1).toString().contains("{1")
                    || Set.of("REGEX", "NESTED", "EACH").contains(rule.getNameAsString());
            assertEquals(requires, !optional, rule.getNameAsString());
        }
    }

    @Test
    void everyOperatorIsKnown() throws IOException {
        assertEquals(names(constants("S2Operator")), new TreeSet<>(CriterionCheck.ALL_OPERATORS));
    }
}
