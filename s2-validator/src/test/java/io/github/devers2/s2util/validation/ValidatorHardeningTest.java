package io.github.devers2.s2util.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 검증기 견고성 시험: build() 뒤 잠금, 목록(EACH) 요소의 순환 참조.
 */
class ValidatorHardeningTest {

    public static class Node {
        private String name;
        private List<Node> children = new ArrayList<>();
        private Node[] array = new Node[0];

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public List<Node> getChildren() {
            return children;
        }

        public Node[] getArray() {
            return array;
        }

        public void setArray(Node[] array) {
            this.array = array;
        }
    }

    @Test
    void builtValidatorCannotBeChangedThroughTheChain() {
        var chain = S2Validator.<Node>builder().field("name", "이름").rule(S2RuleType.REQUIRED);
        S2Validator<Node> validator = chain.build();

        assertThrows(IllegalStateException.class, () -> chain.field("other"));
        assertThrows(IllegalStateException.class, () -> chain.rule(S2RuleType.MAX_LENGTH, 3));
        assertEquals(1, validator.getFields().size());
        assertThrows(UnsupportedOperationException.class, () -> validator.getFields().clear());

        // 같은 체인에서 build() 를 다시 불러도 같은 검증기(잠금 상태 유지)
        assertTrue(chain.build() == validator);
    }

    @Test
    void builtValidatorCannotBeChangedThroughItsRuleObjects() {
        S2Validator<Node> validator = S2Validator.<Node>builder().field("name", "이름")
                .rule(S2RuleType.REQUIRED).ko("원래 문구")
                .rule((String v) -> false).ko("원래 람다 문구")
                .build();
        S2Rule rule = validator.getFields().get(0).getRules().get(0);
        S2Field.S2CustomRule<?, Node> custom = validator.getFields().get(0).getCustomRules().get(0);

        assertThrows(IllegalStateException.class, () -> rule.storeMessage("ko", "바뀜"));
        assertThrows(IllegalStateException.class, () -> rule.ko("바뀜"));
        assertThrows(IllegalStateException.class, () -> custom.storeMessage("ko", "바뀜"));
        assertThrows(IllegalStateException.class, () -> custom.includeEmpty());
        assertThrows(IllegalStateException.class, () -> custom.setIncludeEmpty(true));
        assertThrows(IllegalStateException.class, () -> custom.setFieldName("other"));
        assertEquals("원래 문구", rule.getErrorMessageTemplate(java.util.Locale.KOREAN));
        assertFalse(custom.isIncludeEmpty());

        // 검증기에 넣지 않고 따로 만든 규칙은 그대로 바꿀 수 있다
        assertEquals("문구", ((S2Rule) new S2Rule(S2RuleType.REQUIRED).ko("문구")).getErrorMessageTemplate(java.util.Locale.KOREAN));
    }

    @Test
    void booleanModeStopsAtTheFirstInvalidRowLikeAPlainField() {
        java.util.List<java.util.Map<String, Object>> rows = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            rows.add(java.util.Map.of("qty", i));
        }
        java.util.Map<String, Object> data = java.util.Map.of("rows", rows);
        java.util.List<Object> checked = new java.util.ArrayList<>();
        java.util.function.Predicate<Integer> atMostOne = qty -> {
            checked.add(qty);
            return qty <= 1;
        };
        assertFalse(S2Validator.of(data, false).field("rows[].qty").rule(atMostOne).validate());
        assertEquals(java.util.List.of(0, 1, 2), checked);

        // 오류를 모으는 검증은 모든 행을 본다
        checked.clear();
        S2ValidationResult all = S2Validator.<java.util.Map<String, Object>>builder().field("rows[].qty").rule(atMostOne).build()
                .validateAll(data);
        assertEquals(5, checked.size());
        assertEquals(java.util.Set.of("rows[2].qty", "rows[3].qty", "rows[4].qty"), all.toMap().keySet());
    }

    @Test
    void eachElementThatIsAnAncestorIsReportedAsCircular() {
        S2Validator<Object> item = S2Validator.builder().field("name", "이름").rule(S2RuleType.REQUIRED).build();
        S2Validator<Node> validator = S2Validator.<Node>builder()
                .field("children", "자식").rule(S2RuleType.EACH, item)
                .field("array", "배열").rule(S2RuleType.EACH, item)
                .build();

        Node root = new Node();
        root.setName("root");
        root.getChildren().add(root); // 자기 자신을 자식으로
        root.setArray(new Node[] { root });

        S2ValidationResult result = validator.validateAll(root);

        assertFalse(result.isValid());
        assertTrue(result.toMap().containsKey("children[0]"), result.toString());
        assertTrue(result.toMap().containsKey("array[0]"), result.toString());
    }

    @Test
    void eachWithoutCycleStillValidatesElements() {
        S2Validator<Object> item = S2Validator.builder().field("name", "이름").rule(S2RuleType.REQUIRED).build();
        S2Validator<Node> validator = S2Validator.<Node>builder()
                .field("children", "자식").rule(S2RuleType.EACH, item)
                .build();

        Node root = new Node();
        root.setName("root");
        Node child = new Node();
        root.getChildren().add(child); // 이름 없음 → 오류

        S2ValidationResult result = validator.validateAll(root);

        assertTrue(result.toMap().containsKey("children[0].name"), result.toString());
    }
}
