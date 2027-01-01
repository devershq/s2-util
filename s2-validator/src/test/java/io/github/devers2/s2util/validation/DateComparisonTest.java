package io.github.devers2.s2util.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.devers2.s2util.json.S2JsonUtil;

/**
 * {@code DATE_AFTER}·{@code DATE_BEFORE} 가 날짜가 아닌 시각·년월·연도와 시간대가 붙은 글자도 비교하는지, 비교하지 못하면 브라우저 콘솔에
 * 알리는지 확인한다(서버 로그는 {@link ReferenceTypoWarningTest}). 이전에는 이런 값이면 순서가 틀려도 양쪽 모두 조용히 통과했다.
 */
public class DateComparisonTest {

    private static Context js;

    @BeforeAll
    static void setUp() throws IOException {
        String source;
        try (InputStream is = DateComparisonTest.class.getResourceAsStream("/META-INF/resources/s2-util/js/s2.validator.js")) {
            source = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        js = Context.newBuilder("js").allowHostAccess(HostAccess.ALL).option("engine.WarnInterpreterOnly", "false").build();
        js.eval("js", "var warnings = []; var console = { log() {}, warn(m) { warnings.push(m); }, error() {} };");
        js.eval("js", source.replaceAll("export\\s+const\\s+", "const ") + "\nglobalThis.__S2Validator = S2Validator;\n");
    }

    @AfterAll
    static void tearDown() {
        js.close();
    }

    @BeforeEach
    void clearWarnings() {
        js.eval("js", "warnings.length = 0");
    }

    private static S2Validator<Map<String, Object>> validator(S2RuleType type) {
        return S2Validator.<Map<String, Object>>builder().field("end", "종료").rule(type, "start").build();
    }

    private static boolean server(S2RuleType type, Object end, Object start) {
        return validator(type).validateAll(new HashMap<>(Map.of("end", end, "start", start)), Locale.KOREAN).isValid();
    }

    private static boolean client(S2Validator<?> validator, Map<String, Object> data) {
        Value errors = js.eval("js", "(r, d) => __S2Validator.check(r, JSON.parse(d))")
                .execute(validator.getRulesJson(Locale.KOREAN), S2JsonUtil.toJson(data));
        return errors.getMemberKeys().isEmpty();
    }

    private static boolean client(S2RuleType type, Object end, Object start) {
        return client(validator(type), Map.of("end", end, "start", start));
    }

    /** 종료 값, 시작 값, 종료가 시작보다 이른지(-1)·같은지(0)·늦은지(1) */
    static Stream<Arguments> readableTexts() {
        return Stream.of(
                // 시각(<input type="time">)
                Arguments.of("10:30", "09:00", 1), Arguments.of("09:00", "10:30", -1), Arguments.of("10:30", "10:30", 0),
                Arguments.of("10:30:15", "10:30", 1), Arguments.of("10:30:15.999", "10:30:15", 0), Arguments.of(" 23:59 ", "00:00", 1),
                // 년월(<input type="month">)은 그 달 1일
                Arguments.of("2026-02", "2026-01", 1), Arguments.of("2025-12", "2026-01", -1), Arguments.of("2026.01", "2026-01", 0),
                Arguments.of("2026-01", "2026-01-15", -1), Arguments.of("2026-02", "20260115", 1),
                // 연도는 그해 1월 1일
                Arguments.of("2026", "2025", 1), Arguments.of(2024, 2025, -1), Arguments.of("2026", "2026-01-01", 0),
                // 시간대가 붙은 일시(toISOString 등)
                Arguments.of("2026-01-02T00:00:00.000Z", "2026-01-01T23:00:00Z", 1), Arguments.of("2026-01-01T00:00Z", "2026-01-01T00:01Z", -1),
                Arguments.of("2026-01-02T00:00:00+09:00", "2026-01-01T15:00:00Z", 0), Arguments.of("2026-01-02T00:00:00+0900", "2026-01-01T16:00:00Z", -1),
                Arguments.of("2026-01-01T10:00:00-05:00", "2026-01-01 14:00:00+00:00", 1),
                // 전부터 비교하던 값
                Arguments.of("2026-01-02", "2026.01.01.", 1), Arguments.of("2026-01-02T10:30", "2026-01-02 11:00", -1), Arguments.of(20260102, "2026-01-02", 0));
    }

    @ParameterizedTest(name = "{0} ↔ {1}")
    @MethodSource("readableTexts")
    @DisplayName("글자로 온 시각·년월·연도·시간대 일시를 서버와 브라우저가 똑같이 비교한다")
    void textsAreCompared(Object end, Object start, int order) {
        assertEquals(order >= 0, server(S2RuleType.DATE_AFTER, end, start), "서버 DATE_AFTER");
        assertEquals(order <= 0, server(S2RuleType.DATE_BEFORE, end, start), "서버 DATE_BEFORE");
        assertEquals(order >= 0, client(S2RuleType.DATE_AFTER, end, start), "브라우저 DATE_AFTER");
        assertEquals(order <= 0, client(S2RuleType.DATE_BEFORE, end, start), "브라우저 DATE_BEFORE");
        assertEquals(0, js.eval("js", "warnings.length").asInt());
    }

    /** 읽을 수 없거나(없는 시각·달·시간대, 뜻이 둘인 여섯 자리) 시각과 날짜를 섞으면 비교하지 않고 통과한다. */
    @Test
    void otherTextsPass() {
        for (Object end : List.of("24:30", "10:60", "10:30Z", "9:00", "2026-13", "202601", "2026-1", "2026-W05", "01/02/2026", "abc",
                "2026-01-02T00:00:00+19:00", "2026-01-02T00:00:00+09:60", "2026-02-30T00:00:00Z")) {
            for (Object start : List.of("2099-12-31", "23:59")) {
                for (S2RuleType type : List.of(S2RuleType.DATE_AFTER, S2RuleType.DATE_BEFORE)) {
                    assertEquals(true, server(type, end, start), "서버 " + end + " " + start);
                    assertEquals(true, client(type, end, start), "브라우저 " + end + " " + start);
                }
            }
        }
        for (S2RuleType type : List.of(S2RuleType.DATE_AFTER, S2RuleType.DATE_BEFORE)) {
            assertEquals(true, server(type, "10:30", "2026-01-01"));
            assertEquals(true, client(type, "10:30", "2026-01-01"));
        }
    }

    static Stream<Arguments> javaTypes() {
        return Stream.of(Arguments.of(LocalTime.of(9, 0), LocalTime.of(18, 0)), Arguments.of(LocalTime.of(9, 0), "09:01"),
                Arguments.of(java.sql.Time.valueOf("09:00:00"), LocalTime.NOON),
                Arguments.of(YearMonth.of(2026, 1), YearMonth.of(2026, 2)), Arguments.of("2026-01", YearMonth.of(2026, 2)),
                Arguments.of(YearMonth.of(2026, 1), LocalDate.of(2026, 1, 2)), Arguments.of(Year.of(2025), Year.of(2026)),
                Arguments.of(calendar(2026, 1, 1), calendar(2026, 1, 2)), Arguments.of(calendar(2026, 1, 1), "2026-01-02"));
    }

    private static GregorianCalendar calendar(int year, int month, int day) {
        return GregorianCalendar.from(LocalDate.of(year, month, day).atStartOfDay(ZoneId.systemDefault()));
    }

    @ParameterizedTest(name = "{0} < {1}")
    @MethodSource("javaTypes")
    @DisplayName("LocalTime·Time·YearMonth·Year·Calendar 필드를 비교한다")
    void javaTypesAreCompared(Object earlier, Object later) {
        assertEquals(false, server(S2RuleType.DATE_AFTER, earlier, later));
        assertEquals(true, server(S2RuleType.DATE_AFTER, later, earlier));
        assertEquals(true, server(S2RuleType.DATE_BEFORE, earlier, later));
        assertEquals(false, server(S2RuleType.DATE_BEFORE, later, earlier));
    }

    /** 규칙만 따로 쓰면 필드도, 필드를 가진 객체도 없을 수 있다. */
    @Test
    void ruleAloneHasNeitherAFieldNorAnOwner() {
        S2Rule rule = new S2Rule(S2RuleType.DATE_AFTER, "start");
        assertEquals(true, rule.isValid(LocalTime.NOON, null, Map.of("start", "2026-01-01")));
        assertEquals(false, rule.isValid(LocalTime.NOON, null, Map.of("start", "12:01")));
    }

    /** DATE 는 지금처럼 날짜와 일시만 받는다. 비교가 읽는 글자를 늘려도 넓어지지 않아야 한다. */
    @Test
    void dateRuleStillAcceptsDatesOnly() {
        S2Validator<Map<String, Object>> date = S2Validator.<Map<String, Object>>builder().field("v", "값").rule(S2RuleType.DATE).build();
        for (Object text : List.of("10:30", "2026-01", "2026", 2026, "2026-01-02T00:00:00Z", "2026-01-02T00:00:00+09:00")) {
            assertEquals(false, date.validateAll(new HashMap<>(Map.of("v", text)), Locale.KOREAN).isValid(), "서버 " + text);
            assertEquals(false, client(date, Map.of("v", text)), "브라우저 " + text);
        }
        assertEquals(true, date.validateAll(new HashMap<>(Map.of("v", calendar(2026, 1, 1))), Locale.KOREAN).isValid());
    }

    @Test
    void timeOrMonthInsteadOfTheFieldNameIsRejected() {
        for (Object criterion : List.of("09:00", "2026-01", "2026", 2026, "2026-01-02T00:00:00Z", YearMonth.of(2026, 1))) {
            assertThrows(IllegalArgumentException.class, () -> new S2Rule(S2RuleType.DATE_AFTER, criterion), String.valueOf(criterion));
        }
    }

    /** 비교하지 못하는 까닭이 선언에 있으면 콘솔에 한 번만 알린다. 사용자가 잘못 적은 글자를 DATE 가 잡는 정상 선언에서는 알리지 않는다. */
    @Test
    void browserTellsOnceThatNothingWasCompared() {
        S2Validator<Map<String, Object>> rows = S2Validator.<Map<String, Object>>builder()
                .field("items[].until", "종료").rule(S2RuleType.DATE_AFTER, "items[].since").build();
        Map<String, Object> mixed = Map.of("items", List.of(Map.of("until", "10:30", "since", "2026-01-01"), Map.of("until", "11:30", "since", "2026-01-01")));
        client(rows, mixed);
        client(rows, mixed);
        assertEquals(1, js.eval("js", "warnings.length").asInt());
        assertEquals(true, js.eval("js", "warnings[0].includes('items[].until') && warnings[0].includes('DATE_AFTER')").asBoolean());
        js.eval("js", "warnings.length = 0");

        S2Validator<Map<String, Object>> noFormat = S2Validator.<Map<String, Object>>builder().field("to", "끝").rule(S2RuleType.DATE_AFTER, "from").build();
        client(noFormat, Map.of("to", "2026-01-02", "from", "01/01/2026"));
        assertEquals(0, js.eval("js", "warnings.length").asInt(), "비교 대상만 잘못 적힌 글자");
        client(noFormat, Map.of("to", "01/02/2026", "from", "01/01/2026"));
        assertEquals(1, js.eval("js", "warnings.length").asInt(), "DATE 없이 읽지 못하는 글자");
        js.eval("js", "warnings.length = 0");

        S2Validator<Map<String, Object>> withFormat = S2Validator.<Map<String, Object>>builder()
                .field("till", "끝").rule(S2RuleType.DATE).rule(S2RuleType.DATE_AFTER, "from").build();
        client(withFormat, Map.of("till", "01/02/2026", "from", "2026-01-01"));
        assertEquals(0, js.eval("js", "warnings.length").asInt(), "DATE 가 오류로 알린다");
    }
}
