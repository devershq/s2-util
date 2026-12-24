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
import java.util.List;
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
}
