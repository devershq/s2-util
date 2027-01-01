package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

/** S2StringUtil·S2DateUtil·S2Template 의 조사·시각·바인딩 경계값 회귀 시험 */
class S2TextAndDateFixesTest {

    @Test
    void controlCharactersDoNotBreakJosaOrNumberChecks() {
        assertEquals("\u0001", S2StringUtil.appendJosa("\u0001", "을"));
        assertEquals("\u0000 잘못됨", S2StringUtil.formatMessage("{0|이} 잘못됨", "\u0000"));
        assertFalse(S2StringUtil.hasBatchim("\u0000"));
        assertTrue(S2StringUtil.isNaN("\u0000"));
        assertTrue(S2StringUtil.isNaN(null));
        assertTrue(S2StringUtil.isNaN(" "));
        assertTrue(S2StringUtil.isNaN("10d"));
        assertFalse(S2StringUtil.isNaN(" 1.5 "));
    }

    @Test
    void josaLooksThroughNestedAndRepeatedBrackets() {
        assertEquals("수임인(이승수(대표))을", S2StringUtil.appendJosa("수임인(이승수(대표))", "을"));
        assertEquals("수임인(갑)(을)을", S2StringUtil.appendJosa("수임인(갑)(을)", "을"));
        assertEquals("\"계약서(초안)\"를", S2StringUtil.appendJosa("\"계약서(초안)\"", "을"));
        assertEquals("「계약서」(초안)를", S2StringUtil.appendJosa("「계약서」(초안)", "을"));
        assertEquals("[[공지]]가", S2StringUtil.appendJosa("[[공지]]", "이"));
        // 짝이 맞지 않으면 이전처럼 마지막 여는 괄호를 기준으로 한다
        assertEquals("수임인(갑))을", S2StringUtil.appendJosa("수임인(갑))", "을"));
        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> S2StringUtil.appendJosa("(".repeat(200_000) + ")".repeat(200_000), "을"));
    }

    @Test
    void anUnclosedPlaceholderDoesNotTakeQuadraticTime() {
        String template = "{0|".repeat(30_000);
        assertEquals(template, assertTimeoutPreemptively(Duration.ofSeconds(1),
                () -> S2StringUtil.formatMessage(template, "a")));
        assertEquals("사과가 {9} 책", S2StringUtil.formatMessage("{0|이} {9} {1}", "사과", "책"));
    }

    @Test
    void dateFormatHandlesTimeOnlyValuesAndCalendars() {
        assertEquals("20:11", S2DateUtil.dateFormat(java.sql.Time.valueOf("20:11:12"), "HH:mm"));
        assertEquals("20:11", S2DateUtil.dateFormat(LocalTime.of(20, 11, 12), "HH:mm"));
        assertEquals("20:11 +09:00", S2DateUtil.dateFormat(OffsetTime.of(20, 11, 12, 0, ZoneOffset.ofHours(9)), "HH:mm XXX"));
        assertEquals("20:11:12", S2DateUtil.dateFormat(LocalTime.of(20, 11, 12), "yyyy-MM-dd"), "no date in the value");
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        calendar.setTimeInMillis(1735052400000L);
        assertEquals("2024-12-25 00:00", S2DateUtil.dateFormat(calendar, "yyyy-MM-dd HH:mm"));
        assertEquals("2024-05-01", S2DateUtil.dateFormat(YearMonth.of(2024, 5), "yyyy-MM-dd"));
        LocalDateTime noOffset = LocalDateTime.of(2024, 1, 2, 3, 4);
        assertEquals(noOffset.toString(), S2DateUtil.dateFormat(noOffset, "yyyy-MM-dd XXX"), "the original value as documented");
        assertThrows(IllegalArgumentException.class, () -> S2DateUtil.dateFormat("20240101", "bbbb"));
    }

    @Test
    void dateFormatDoesNotReadZonesOrHalfDaysAsTime() {
        String pattern = "yyyy-MM-dd HH:mm:ss";
        Map<String, String> expected = new LinkedHashMap<>();
        // 끝의 오프셋·지역은 시각이 아니다
        expected.put("2024-01-05T10:20+09:00", "2024-01-05 10:20:00");
        expected.put("2024-01-05T10:20-05:00", "2024-01-05 10:20:00");
        expected.put("2024-01-05T10:20+09:00[Asia/Seoul]", "2024-01-05 10:20:00");
        expected.put("2024-01-05 10:20 GMT+9", "2024-01-05 10:20:00");
        expected.put("20240105T1020+0900", "2024-01-05 10:20:00");
        expected.put("2024-01-05T10:20:30.123-05:00", "2024-01-05 10:20:30");
        expected.put("2024-01-05+09:00", "2024-01-05 00:00:00");
        expected.put("2024-01-05T10:20Z", "2024-01-05 10:20:00");
        // '-' 는 날짜의 구분 기호이기도 하다
        expected.put("2024-01-05", "2024-01-05 00:00:00");
        expected.put("2024-01-05-10:30", "2024-01-05 10:30:00");
        // 12시간 표기
        expected.put("2024. 1. 5. 오후 3:30:00", "2024-01-05 15:30:00");
        expected.put("2024. 1. 5. 오전 12:30:00", "2024-01-05 00:30:00");
        expected.put("2024년 1월 5일 오후 12시 30분", "2024-01-05 12:30:00");
        expected.put("2024-01-05 3:30 PM", "2024-01-05 15:30:00");
        expected.put("2024-01-05 오후 15:30", "2024-01-05 15:30:00");
        // 붙여 쓴 날짜 뒤의 한 자리 시
        expected.put("20240105 1:30", "2024-01-05 01:30:00");
        expected.put("2024-01-05 930", "2024-01-05 09:30:00");
        // 연도로 시작하지 않거나 자리를 정할 수 없으면 원래 값
        for (String unknown : List.of("24-01-05", "10:30:05", "240105 10:20", "05/01/2024", "2024-115", "2024-1-150",
                "240105", "900105", "2401051010", "240105101005")) {
            expected.put(unknown, unknown);
        }
        // 앞 네 자리가 연도로 보이거나, 두 자리 연도로 읽으면 없는 날짜가 되는 숫자
        expected.put("202601", "2026-01-01 00:00:00");
        expected.put("2026010109", "2026-01-01 09:00:00");
        expected.put("999912", "9999-12-01 00:00:00");
        expected.put("2401-05", "2401-05-01 00:00:00");
        expected.forEach((text, formatted) -> assertEquals(formatted, S2DateUtil.dateFormat(text, pattern), text));
        assertEquals("2024-01-05", S2DateUtil.dateFormat(20240105.0, "yyyy-MM-dd"), "a number read as Double");
        assertEquals("2024-01-05", S2DateUtil.dateFormat(20240105, "yyyy-MM-dd"));
    }

    @Test
    void offsetPatternsWorkForDateAndForTheMaximumDate() {
        String pattern = "yyyy-MM-dd'T'HH:mm:ssXXX";
        TimeZone before = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        try {
            assertEquals("1970-01-01T09:00:00+09:00", S2DateUtil.dateFormat(new Date(0), pattern));
            assertEquals("1970-01-01T09:00:00+09:00", S2DateUtil.dateFormat(new java.sql.Timestamp(0), pattern));
            assertEquals("2023-05-05T00:00:00+09:00",
                    S2DateUtil.getValidatedOrMaximumDateString("2023-05-05T10:10:00+09:00", pattern, LocalDate.of(2024, 1, 1)));
        } finally {
            TimeZone.setDefault(before);
        }
    }

    @Test
    void relativeTimeBucketsStartAtTheExactMinute() {
        LocalDateTime now = LocalDateTime.now();
        assertEquals("10분 전", S2DateUtil.formatRelativeTime(now.minusMinutes(10), false));
        assertEquals("30분 전", S2DateUtil.formatRelativeTime(now.minusMinutes(30), false));
        assertEquals("방금 전", S2DateUtil.formatRelativeTime(now.minusMinutes(9), false));
    }

    @Test
    void compareDatesUsesTheInstantWhenThePatternHasAnOffset() {
        String pattern = "yyyy-MM-dd'T'HH:mmXXX";
        assertTrue(S2DateUtil.compareDates("2025-01-01T00:00+09:00", "2024-12-31T20:00+00:00", pattern) < 0);
        assertEquals(0, S2DateUtil.compareDates("2025-01-01T09:00+09:00", "2025-01-01T00:00Z", pattern));
        assertTrue(S2DateUtil.compareDates("2025-01-02", "2025-01-01", "yyyy-MM-dd") > 0);
    }

    @Test
    void maximumDateStringAcceptsATimePattern() {
        assertEquals("2024-01-01 00:00", S2DateUtil.getValidatedOrMaximumDateString("2024-01-01 10:00", "yyyy-MM-dd HH:mm",
                LocalDate.of(2024, 5, 1)));
    }

    @Test
    void templateKeepsBlankAffixesAndStripsKeys() {
        assertEquals("WHERE a x", S2Template.of("WHERE{{=v}}x").bind("v", "a", " ", " ").render());
        assertEquals("WHERE a x", S2Template.of("WHERE{{=v}}x").bindWhen("v", true, "a", " ", " ").render());
        assertEquals("[a]", S2Template.of("[{{= v }}]").bind(" v ", "a").render());
        assertEquals("[]", S2Template.of("[{{=v}}]").bind("v", null, " ", " ").render());
        assertEquals("[1]", S2Template.of("[{{=v}}]").bindIn("v ", List.of(1)).render());
    }

    /** boolean 조건을 따로 받는 메서드가 있을 때는 내용이 기본형이면 어느 쪽인지 정할 수 없어 컴파일되지 않았다 */
    @Test
    void bindWhenTakesAPrimitiveContentWithABooleanCondition() {
        assertEquals("LIMIT 10", S2Template.of("{{=n}}").bindWhen("n", true, 10, "LIMIT ").render());
        assertEquals("", S2Template.of("{{=n}}").bindWhen("n", false, 10, "LIMIT ").render());
        assertEquals("", S2Template.of("{{=n}}").bindWhen("n", false, () -> {
            throw new AssertionError("조건이 거짓이면 부르지 않는다");
        }).render());
        assertEquals("(10)", S2Template.of("{{=n}}").bindWhen("n", 1 < 2, () -> 10, "(", ")").render());
    }
}
