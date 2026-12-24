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

    /** 서버 오류를 필드별로 모은 것(처음 나온 순서) — 브라우저 check() 의 결과와 같은 모양 */
    private static String serverErrors(S2Validator<Map<String, Object>> validator, Map<String, Object> data) {
        Map<String, List<String>> byField = new LinkedHashMap<>();
        errors(validator, data).forEach(e -> byField.computeIfAbsent(e.fieldName(), k -> new ArrayList<>()).add(e.defaultMessage()));
        return S2JsonUtil.toJson(byField);
    }

    private static String clientErrors(S2Validator<?> validator, Map<String, Object> data) {
        return js.eval("js", "(r, d) => JSON.stringify(__S2Validator.check(r, JSON.parse(d)))")
                .execute(validator.getRulesJson(Locale.KOREAN), S2JsonUtil.toJson(data)).asString();
    }

    private static S2FieldStep.BuilderStartStep<Map<String, Object>> builder() {
        return S2Validator.<Map<String, Object>>builder();
    }

    /** 늘 거짓이 되는 조건은 규칙이 조용히 실행되지 않는 대신 만들 때 실패한다. */
    @Test
    void conditionThatIsNeverSatisfiedCannotBeCreated() {
        List<S2Condition> none = new ArrayList<>();
        assertThrows(IllegalArgumentException.class, () -> none.add(new S2Condition("type", List.of("A", "B"))));
        assertThrows(IllegalArgumentException.class, () -> none.add(new S2Condition("type", new String[] { "A" })));
        assertThrows(IllegalArgumentException.class, () -> none.add(new S2Condition("type", S2Operator.NE, new int[] { 1 })));
        assertThrows(IllegalArgumentException.class, () -> none.add(new S2Condition(" ", "A")));
        assertThrows(IllegalArgumentException.class, () -> none.add(new S2Condition(null, "A")));
        var name = builder().field("name", "이름").rule(S2RuleType.REQUIRED);
        assertThrows(IllegalArgumentException.class, () -> name.when("items[].type", "A"));
        assertDoesNotThrow(() -> builder().field("items[].name", "이름").rule(S2RuleType.REQUIRED).when("items[].type", "A").build());
    }

    /** when("type", "") 은 when("type", null) 과 같이 "비어 있을 때"다. */
    @Test
    void blankConditionValueMeansAnEmptyField() {
        for (S2Operator operator : List.of(S2Operator.EQ, S2Operator.NE)) {
            var validator = builder().field("name", "이름").rule(S2RuleType.REQUIRED).when("type", operator, "").build();
            for (Object type : java.util.Arrays.asList(null, "", " ", "A")) {
                Map<String, Object> data = map("type", type, "name", "");
                boolean empty = type == null || type.toString().isBlank();
                assertEquals(empty == (operator == S2Operator.EQ) ? Set.of("name") : Set.of(), server(validator, data), operator + " " + type);
                assertEquals(server(validator, data), client(validator, data), operator + " " + type);
            }
        }
        // 서버를 거치지 않은 규칙 JSON 의 빈 글자도 같다
        String rules = "[{\"name\":\"n\",\"rules\":[{\"type\":\"REQUIRED\",\"message\":\"필수\"}],\"conditions\":[[{\"field\":\"t\",\"value\":\"\"}]]}]";
        assertEquals("n", js.eval("js", "(r) => Object.keys(__S2Validator.check(r, { t: '' })).join()").execute(rules).asString());
    }

    /** 기준값을 잘못 주면 늘 통과하는 규칙이 되는 대신 만들 때 실패한다. */
    @Test
    void criterionThatWouldNeverBeCheckedIsRejected() {
        for (Object date : List.of(java.time.LocalDate.of(2025, 1, 1), java.time.LocalTime.NOON, new java.util.Date(), "2025-01-01", "20250101")) {
            assertThrows(IllegalArgumentException.class, () -> rule(S2RuleType.DATE_AFTER, date), date.toString());
            assertThrows(IllegalArgumentException.class, () -> rule(S2RuleType.DATE_BEFORE, date), date.toString());
        }
        assertThrows(IllegalArgumentException.class, () -> new S2Rule(S2RuleType.EQUALS_FIELD));
        assertThrows(IllegalArgumentException.class,
                () -> rule(S2RuleType.REGEX, java.util.regex.Pattern.compile("[a-z]+", java.util.regex.Pattern.CASE_INSENSITIVE)));
        assertEquals(Set.of("v"), server(rule(S2RuleType.REGEX, java.util.regex.Pattern.compile("[a-z]+")), map("v", "ABC")));
    }

    /** 숫자 타입으로 받은 20250101 도 브라우저가 보는 글자로 판정한다. */
    @Test
    void numericDateIsJudgedByItsText() {
        assertEquals(Set.of(), server(rule(S2RuleType.DATE, null), map("v", 20250101)));
        assertEquals(Set.of("v"), server(rule(S2RuleType.DATE, null), map("v", 20251301L)));
        var after = rule(S2RuleType.DATE_AFTER, "start");
        assertEquals(Set.of("v"), server(after, map("v", 20250101, "start", 20250201)));
        assertEquals(Set.of(), server(after, map("v", 20250301L, "start", "2025-02-01")));
    }

    /** 언어가 같고 국가가 다른 메시지는 서로 덮어쓰지 않는다. */
    @Test
    void messagesOfTwoCountriesAreKeptApart() {
        S2Rule rule = new S2Rule(S2RuleType.REQUIRED);
        rule.message("不能为空", Locale.SIMPLIFIED_CHINESE).message("不能為空", Locale.TRADITIONAL_CHINESE);
        assertEquals("不能为空", rule.getErrorMessageTemplate(Locale.SIMPLIFIED_CHINESE));
        assertEquals("不能為空", rule.getErrorMessageTemplate(Locale.TRADITIONAL_CHINESE));
        assertEquals("不能為空", rule.getErrorMessageTemplate(Locale.forLanguageTag("zh-Hant-TW")));
        assertEquals("不能为空", rule.getErrorMessageTemplate(Locale.CHINESE));

        // 국가까지 준 메시지 하나만 있으면 그 언어 전체에 쓴다. Locale.ROOT 는 모든 언어
        S2Rule korea = new S2Rule(S2RuleType.REQUIRED);
        korea.message("필수", Locale.KOREA).message("required", Locale.ROOT);
        assertEquals("필수", korea.getErrorMessageTemplate(Locale.KOREAN));
        assertEquals("required", korea.getErrorMessageTemplate(Locale.FRENCH));

        var custom = builder().field("v", "값").rule((String v) -> false).message("不能为空", Locale.SIMPLIFIED_CHINESE)
                .message("不能為空", Locale.TRADITIONAL_CHINESE).build();
        List<String> shown = new ArrayList<>();
        custom.validate(map("v", "x"), e -> shown.add(e.defaultMessage()), Locale.SIMPLIFIED_CHINESE);
        assertEquals(List.of("不能为空"), shown);
    }

    static class Code {
        @jakarta.validation.constraints.Pattern(regexp = "[A-Z]{1}[0-9]{3}", message = "형식은 {regexp} 입니다")
        String code = "x";
    }

    /** 문구에 든 정규식의 {1} 은 자리표시자가 아니다. */
    @Test
    void criterionInsideACompletedMessageIsNotSubstitutedAgain() {
        var validator = builder().field("v", "코드").rule(S2RuleType.REGEX, "[A-Z]{1}[0-9]{3}").ko("{0|은} {1} 형식입니다.").build();
        String expected = errors(validator, map("v", "x")).get(0).defaultMessage();
        assertEquals("코드는 [A-Z]{1}[0-9]{3} 형식입니다.", expected);
        assertEquals(expected, errors(S2Validator.fromJson(validator.getRulesJson(Locale.KOREAN)), map("v", "x")).get(0).defaultMessage());

        List<String> converted = new ArrayList<>();
        S2BeanValidation.of(Code.class).toBuilder().build().validate(new Code(), e -> converted.add(e.defaultMessage()), Locale.KOREAN);
        assertEquals(List.of("형식은 [A-Z]{1}[0-9]{3} 입니다"), converted);
    }

    /** 같은 필드를 두 번 선언하거나 목록 자신의 규칙과 행 규칙을 함께 걸어도 브라우저의 문구·순서가 서버와 같다. */
    @Test
    void browserKeepsEveryMessageInTheServerOrder() {
        var twice = builder().field("amount", "금액").rule(S2RuleType.NUMBER).field("amount", "금액").rule(S2RuleType.MIN_LENGTH, 5)
                .when("type", "A").field("rows[].n", "번호").rule(S2RuleType.NUMBER).field("rows[].n", "번호").rule(S2RuleType.MAX_LENGTH, 1).build();
        Map<String, Object> data = map("type", "A", "amount", "x", "rows", List.of(map("n", "ab")));
        assertEquals(2, errors(twice, data).stream().filter(e -> e.fieldName().equals("amount")).count());
        assertEquals(serverErrors(twice, data), clientErrors(twice, data));

        S2Validator<Map<String, Object>> row = builder().field("n", "번호").rule(S2RuleType.REQUIRED).build();
        Map<String, Object> list = map("rows", List.of(map("n", ""), map("n", "1")));
        for (var validator : List.of(builder().field("rows", "목록").rule(S2RuleType.MAX_SIZE, 1).rule(S2RuleType.EACH, row).build(),
                builder().field("rows", "목록").rule(S2RuleType.EACH, row).rule(S2RuleType.MAX_SIZE, 1).build())) {
            assertEquals(2, errors(validator, list).size());
            assertEquals(serverErrors(validator, list), clientErrors(validator, list));
        }
    }

    /** check(): 점 경로의 부모가 없으면 서버처럼 빈 값으로 보고, 없는 중첩 객체·null 요소는 건너뛴다. */
    @Test
    void missingParentOfADottedFieldIsAnEmptyValueInTheBrowserToo() {
        S2Validator<Map<String, Object>> zip = builder().field("zip", "우편번호").rule(S2RuleType.REQUIRED).field("geo.lat", "위도")
                .rule(S2RuleType.REQUIRED).build();
        var dotted = builder().field("address.zip", "우편번호").rule(S2RuleType.REQUIRED).build();
        var nested = builder().field("address", "주소").rule(S2RuleType.NESTED, zip).build();
        var rows = builder().field("rows[].address.zip", "우편번호").rule(S2RuleType.REQUIRED).field("tags[]", "태그")
                .rule(S2RuleType.REQUIRED).build();
        List<Map<String, Object>> samples = List.of(map(), map("address", null), map("address", map("zip", "")),
                map("address", map("zip", "1", "geo", null)), map("rows", java.util.Arrays.asList(map("id", 1), null, map("id", 2, "address", null))),
                map("tags", java.util.Arrays.asList("a", null, "")));
        for (var validator : List.of(dotted, nested, rows)) {
            for (Map<String, Object> data : samples) {
                assertEquals(serverErrors(validator, data), clientErrors(validator, data), data.toString());
            }
        }
        assertEquals(Set.of("address.zip"), client(dotted, map()));
        assertEquals(Set.of(), client(nested, map()));
        assertEquals(Set.of("tags[2]"), client(rows, map("tags", java.util.Arrays.asList("a", null, ""))));
    }

    @Test
    void singleValueExceptionNamesTheResolvedLabel() {
        S2Validator.setMessageResolver((key, locale) -> "term.name".equals(key) ? Optional.of("이름") : Optional.empty());
        var e = assertThrows(S2ValidationException.class, () -> S2Validator.check("", "#{term.name}").validate(Locale.KOREAN));
        assertEquals("이름", e.getFieldName());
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
