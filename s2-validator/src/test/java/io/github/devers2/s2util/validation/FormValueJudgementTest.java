package io.github.devers2.s2util.validation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.ConvertGroup;
import jakarta.validation.groups.Default;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.json.S2JsonUtil;

/**
 * 폼에서 온 값이 서버의 타입(Double, Float, boolean, Time)으로 바뀐 뒤에도 브라우저와 같게 판정되는지, 규칙을 잘못 만들었을 때 조용히
 * 무검증이 되지 않는지 확인한다.
 */
public class FormValueJudgementTest {

    private static Context js;

    @BeforeAll
    static void setUp() throws IOException {
        String source;
        try (InputStream is = FormValueJudgementTest.class.getResourceAsStream("/META-INF/resources/s2-util/js/s2.validator.js")) {
            source = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        js = Context.newBuilder("js").allowHostAccess(HostAccess.ALL).option("engine.WarnInterpreterOnly", "false").build();
        js.eval("js", "var console = { log() {}, warn() {}, error() {} };");
        js.eval("js", source.replaceAll("export\\s+const\\s+", "const ") + "\nglobalThis.__S2Validator = S2Validator;\n");
    }

    @AfterAll
    static void tearDown() {
        js.close();
    }

    @AfterEach
    void reset() {
        S2Validator.resetAll();
    }

    private static Map<String, Object> map(Object... entries) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((String) entries[i], entries[i + 1]);
        }
        return map;
    }

    private static List<S2Validator.S2ValidationError> errors(S2Validator<Map<String, Object>> validator, Map<String, Object> data) {
        List<S2Validator.S2ValidationError> errors = new ArrayList<>();
        validator.validate(data, errors::add, Locale.KOREAN);
        return errors;
    }

    private static Set<String> server(S2Validator<Map<String, Object>> validator, Map<String, Object> data) {
        Set<String> names = new TreeSet<>();
        errors(validator, data).forEach(e -> names.add(e.fieldName()));
        return names;
    }

    private static Set<String> client(S2Validator<?> validator, Map<String, Object> data) {
        Value errors = js.eval("js", "(r, d) => __S2Validator.check(r, JSON.parse(d))")
                .execute(validator.getRulesJson(Locale.KOREAN), S2JsonUtil.toJson(data));
        return new TreeSet<>(errors.getMemberKeys());
    }

    private static S2Validator<Map<String, Object>> rule(S2RuleType type, Object criterion) {
        return S2Validator.<Map<String, Object>>builder().field("v", "값").rule(type, criterion).build();
    }

    @Test
    void textRulesSeeADoubleAsTheUserTypedIt() {
        assertEquals(Set.of(), server(S2Validator.<Map<String, Object>>builder().field("v", "값").rule(S2RuleType.NUMBER).build(), map("v", 5.0)));
        assertEquals(Set.of(), server(rule(S2RuleType.MAX_LENGTH, 8), map("v", 12345678.0)));
        assertEquals(Set.of(), server(rule(S2RuleType.REGEX, "\\d+(\\.\\d{1,2})?"), map("v", 10.5f)));
        assertEquals(Set.of("v"), server(rule(S2RuleType.MAX_LENGTH, 7), map("v", 12345678.0)));
    }

    @Test
    void floatIsComparedByItsDecimalText() {
        assertEquals(Set.of(), server(rule(S2RuleType.MAX_VALUE, "0.1"), map("v", 0.1f)));
        assertEquals(Set.of("v"), server(rule(S2RuleType.MAX_VALUE, "0.1"), map("v", 0.11f)));
        S2Validator<Map<String, Object>> conditional = S2Validator.<Map<String, Object>>builder()
                .field("memo", "메모").rule(S2RuleType.REQUIRED).when("rate", "0.1").build();
        assertEquals(Set.of("memo"), server(conditional, map("rate", 0.1f)));
    }

    @Test
    void subValidatorCriterionMustBeAValidator() {
        for (S2RuleType type : List.of(S2RuleType.NESTED, S2RuleType.EACH)) {
            assertThrows(IllegalArgumentException.class, () -> new S2Rule(type, "itemValidator"));
            assertThrows(IllegalArgumentException.class,
                    () -> new S2Rule(type, S2Validator.<Object>builder().field("qty", "수량").rule(S2RuleType.REQUIRED)));
        }
    }

    @Test
    void conditionInAWildcardRowLooksAtTheRowFirst() {
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("items[].memo", "메모").rule(S2RuleType.REQUIRED).when("type", "A").build();
        for (Map<String, Object> data : List.of(
                map("items", List.of(map("type", "A", "memo", ""), map("type", "B", "memo", ""))),
                map("type", "A", "items", List.of(map("type", "B", "memo", ""), map("type", "", "memo", ""))),
                map("type", "A", "items", List.of(map("memo", ""))))) {
            assertEquals(server(validator, data), client(validator, data), data.toString());
        }
        assertEquals(Set.of("items[0].memo"),
                server(validator, map("items", List.of(map("type", "A", "memo", ""), map("type", "B", "memo", "")))));
        assertEquals(Set.of("items[1].memo"),
                server(validator, map("type", "A", "items", List.of(map("type", "B", "memo", ""), map("type", "", "memo", "")))));
    }

    @Test
    void booleanConditionReadsCheckboxText() {
        for (S2Operator operator : List.of(S2Operator.EQ, S2Operator.NE)) {
            for (boolean criterion : new boolean[] { true, false }) {
                S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                        .field("memo", "메모").rule(S2RuleType.REQUIRED).when("same", operator, criterion).build();
                for (Object value : new Object[] { "on", "off", "1", "0", "Yes", "no", "true", "x", true, false }) {
                    Map<String, Object> data = map("same", value);
                    assertEquals(server(validator, data), client(validator, data), operator + " " + criterion + " " + value);
                }
            }
        }
        S2Validator<Map<String, Object>> whenChecked = S2Validator.<Map<String, Object>>builder()
                .field("memo", "메모").rule(S2RuleType.REQUIRED).when("same", true).build();
        assertEquals(Set.of("memo"), server(whenChecked, map("same", "on")));
    }

    @Test
    void uncheckedBoxWithTheSpringMarkerIsFalse() {
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("memo", "메모").rule(S2RuleType.REQUIRED).when("same", false).build();
        assertEquals(Set.of("memo"), client(validator, map("_same", "on", "memo", "")));
        assertEquals(Set.of(), client(validator, map("memo", "")));
    }

    @Test
    void largeIntegersAreNotRoundedInTheBrowser() {
        long max = 9007199254740993L;
        S2Validator<Map<String, Object>> validator = rule(S2RuleType.MAX_VALUE, max);
        for (String value : List.of("9007199254740993", "9007199254740994")) {
            assertEquals(server(validator, map("v", value)), client(validator, map("v", value)), value);
        }
        assertEquals(Set.of(), client(validator, map("v", "9007199254740993")));
        assertTrue(rule(S2RuleType.MAX_VALUE, 10).getRulesJson(Locale.KOREAN).contains("\"value\":10"));
        assertTrue(rule(S2RuleType.MAX_VALUE, 0.1).getRulesJson(Locale.KOREAN).contains("\"value\":0.1"));
    }

    @Test
    void hyphenAfterWhitespaceEscapeInAClassIsALiteral() {
        for (String regex : List.of("[^\\s-_]+", "[\\s-_a]+", "[a\\s-]+")) {
            S2Validator<Map<String, Object>> validator = rule(S2RuleType.REGEX, regex);
            for (String value : List.of("ABC123", "a-b", "a_b", "-", "a a", "_")) {
                assertEquals(server(validator, map("v", value)), client(validator, map("v", value)), regex + " " + value);
            }
        }
    }

    @Test
    void readableEmptyRulesPassAndUnreadableOnesBlock() {
        String check = "(r) => Object.keys(__S2Validator.check(r, { a: 'x' })).join()";
        assertEquals("", js.eval("js", check).execute("{\"schemaVersion\":1,\"fields\":[]}").asString());
        for (String broken : List.of("", "{", "{}", "[]", "null")) {
            assertEquals("__system_error__", js.eval("js", check).execute(broken).asString(), broken);
        }
    }

    @Test
    void crossFieldErrorArgumentUsesTheResolvedLabel() {
        S2Validator.setMessageResolver((key, locale) -> "term.pw".equals(key) ? Optional.of("비밀번호") : Optional.empty());
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("pw", "#{term.pw}").rule(S2RuleType.REQUIRED)
                .field("pw2", "비밀번호 확인").rule(S2RuleType.EQUALS_FIELD, "pw").build();

        assertArrayEquals(new Object[] { "비밀번호 확인", "비밀번호" }, errors(validator, map("pw", "a", "pw2", "b")).get(0).errorArgs());
    }

    @Test
    void lambdaOnlyFieldStaysOptionalAfterAJsonRoundTrip() {
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("memo", "메모").rule((String s) -> !s.contains("x")).build();

        assertEquals(Set.of(), server(S2Validator.fromJson(validator.getRulesJson(Locale.KOREAN)), map("memo", "")));
    }

    @Test
    void sqlTimeHasNoDateToCompare() {
        S2Validator<Map<String, Object>> validator = rule(S2RuleType.DATE_AFTER, "start");
        assertDoesNotThrow(() -> assertEquals(Set.of(),
                server(validator, map("v", java.sql.Time.valueOf("10:00:00"), "start", "2026-01-01"))));
    }

    interface Create {
    }

    interface HasCode {
        @NotBlank
        String getCode();
    }

    static class Child {
        @NotBlank
        String zip;
    }

    static class Form implements HasCode {
        @NotNull
        Boolean agree;
        @NotNull
        Integer age;
        @AssertTrue
        boolean terms;
        @Valid
        @ConvertGroup(from = Default.class, to = Create.class)
        Child converted;
        Map<String, @Valid Child> byName;
        List<List<@Valid Child>> grid;
        List<@Valid Child> rows;
        @Size(max = 3, message = "{user.name}은 {max}자 이하")
        String mixedKey;
        @Size(max = 3, message = "\\{max\\}={max}")
        String escaped;

        @Override
        public String getCode() {
            return "c";
        }
    }

    @Test
    void beanValidationConversionIsNotStricterAndReportsWhatItSkips() {
        S2BeanValidation<Form> conversion = S2BeanValidation.of(Form.class);
        Map<String, S2Field<?>> fields = new LinkedHashMap<>();
        conversion.build().getFields().forEach(f -> fields.put(String.valueOf(f.getName()), f));

        assertEquals(Set.of("age", "terms", "rows", "mixedKey", "escaped"), fields.keySet());
        for (String expected : List.of("agree @NotNull", "converted @ConvertGroup", "byName <element @Valid>", "grid <element @Valid>",
                "getCode() @NotBlank")) {
            assertTrue(conversion.serverOnly().contains(expected), expected + " 없음: " + conversion.serverOnly());
        }
        S2Field<?> mixed = fields.get("mixedKey");
        assertTrue(!mixed.getErrorMessage(mixed.getRules().get(0), Locale.KOREAN).contains("{user.name}"));
        S2Field<?> escaped = fields.get("escaped");
        assertEquals("{max}=3", escaped.getErrorMessage(escaped.getRules().get(0), Locale.KOREAN));
    }
}
