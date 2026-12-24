package io.github.devers2.s2util.validation;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.*;

import org.junit.jupiter.api.Test;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;

/** 2.3.0 전체 리뷰에서 찾은 서버 검증 결함의 회귀 시험. */
class ServerReviewFixesTest {

    public record Item(String type, String name) {
    }

    public static class Order {
        public Collection<Item> items;
        public long[] ids;
        public Optional<String> mail = Optional.empty();
        public Map<String, Item> byKey;
        public String memo;
    }

    public static class Base {
        @AssertTrue
        public boolean isOk() {
            return true;
        }
    }

    public static class Bean extends Base {
        @Pattern(regexp = "^[a-z]+$", message = "A")
        @Pattern(regexp = "^.{3,}$", message = "B")
        public String code;
    }

    @Test
    void longInputDoesNotBlockOrOverflow() {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertFalse(new S2Rule(S2RuleType.MIN_VALUE, 1).isValid("1".repeat(200_000) + "x", null));
            assertFalse(new S2Rule(S2RuleType.MAX_VALUE, 1).isValid("9".repeat(1_000_000), null));
            assertFalse(new S2Rule(S2RuleType.EMAIL).isValid("a" + ".a".repeat(100_000), null));
        });
        assertTrue(new S2Rule(S2RuleType.MIN_VALUE, 1).isValid("9".repeat(1000), null));
        assertFalse(new S2Rule(S2RuleType.MIN_VALUE, 1).isValid("9".repeat(1001), null));
        String domain = ("a".repeat(61) + ".").repeat(5) + "com"; // 313자
        assertTrue(new S2Rule(S2RuleType.EMAIL).isValid("abcdef@" + domain, null)); // 320자
        assertFalse(new S2Rule(S2RuleType.EMAIL).isValid("abcdefg@" + domain, null));
    }

    @Test
    void rowConditionsWorkForSets() {
        var validator = S2Validator.<Order>builder().field("items[].name").rule(S2RuleType.REQUIRED).when("items[].type", "A")
                .build();
        Order order = new Order();
        order.items = new LinkedHashSet<>(List.of(new Item("B", null), new Item("A", null)));
        assertEquals(Set.of("items[1].name"), validator.validateAll(order).toMap().keySet());
        order.items = List.of(new Item("B", null), new Item("A", null));
        assertEquals(Set.of("items[1].name"), validator.validateAll(order).toMap().keySet());
    }

    @Test
    void primitiveArrayConditionValuesAreComparedByElement() {
        var validator = S2Validator.<Order>builder().field("memo").rule(S2RuleType.REQUIRED).when("ids", 2).build();
        Order order = new Order();
        order.ids = new long[] { 1, 2 };
        assertFalse(validator.validateAll(order).isValid());
        order.ids = new long[] { 1 };
        assertTrue(validator.validateAll(order).isValid());
    }

    @Test
    void optionalValuesAreJudgedByTheirContent() {
        var validator = S2Validator.<Order>builder().field("mail").rule(S2RuleType.EMAIL).rule(S2RuleType.MAX_LENGTH, 7).build();
        Order order = new Order();
        assertTrue(validator.validateAll(order).isValid());
        order.mail = Optional.of("a@b.com");
        assertTrue(validator.validateAll(order).isValid());
        order.mail = Optional.of("nope");
        assertEquals(1, validator.validateAll(order).getErrors().size());
    }

    @Test
    void eachValidatesMapValues() {
        var row = S2Validator.<Item>builder().field("name").rule(S2RuleType.REQUIRED).build();
        var validator = S2Validator.<Order>builder().field("byKey").rule(S2RuleType.EACH, row).build();
        Order order = new Order();
        order.byKey = Map.of("k1", new Item("A", null));
        assertEquals(Set.of("byKey[k1].name"), validator.validateAll(order).toMap().keySet());
    }

    @Test
    void invalidRegexIsRejectedWhenTheRuleIsCreated() {
        var e = assertThrows(IllegalArgumentException.class, () -> new S2Rule(S2RuleType.REGEX, "[a-z"));
        assertTrue(e.getMessage().contains("[a-z"));
    }

    @Test
    void beanValidationKeepsEveryPatternAndReportsInheritedGetters() {
        var conversion = S2BeanValidation.of(Bean.class);
        assertEquals(2, conversion.build().getFields().get(0).getRules().size());
        assertEquals(List.of("isOk() @AssertTrue"), conversion.serverOnly());
    }

    @Test
    void booleanModeDoesNotBuildMessages() {
        int[] calls = { 0 };
        S2Validator.setMessageResolver((key, locale) -> {
            calls[0]++;
            return Optional.empty();
        });
        try {
            assertFalse(S2Validator.check("nope").rule(S2RuleType.EMAIL).validate());
            assertEquals(0, calls[0]);
        } finally {
            S2Validator.resetMessageResolver();
        }
    }

    @Test
    void messageLanguageTagsWithUnderscoreAreRead() {
        String json = "{\"schemaVersion\":1,\"fields\":[{\"name\":\"memo\",\"rules\":[{\"type\":\"REQUIRED\",\"messages\":{\"%s\":\"X\"}}]}]}";
        S2Validator<Order> validator = S2Validator.fromJson(json.formatted("ko_KR"));
        assertEquals("X", validator.validateAll(new Order(), Locale.KOREAN).getErrors().get(0).defaultMessage());
        assertThrows(IllegalArgumentException.class, () -> S2Validator.fromJson(json.formatted("??")));
    }
}
