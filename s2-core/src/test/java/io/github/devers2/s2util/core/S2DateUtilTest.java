package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;

import org.junit.jupiter.api.Test;

/**
 * 다른 시험이 다루지 않던 S2DateUtil 공개 메서드의 현재 동작을 고정한다.
 */
class S2DateUtilTest {

    @Test
    void formatRelativeTimeUsesBucketsAndDirection() {
        LocalDateTime now = LocalDateTime.now();
        // 메서드 안의 now 가 조금 늦으므로 경계에서 여유를 둔다
        assertEquals("방금 전", S2DateUtil.formatRelativeTime(now.minusMinutes(5), false));
        assertEquals("10분 전", S2DateUtil.formatRelativeTime(now.minusMinutes(20), false));
        assertEquals("30분 전", S2DateUtil.formatRelativeTime(now.minusMinutes(45), false));
        assertEquals("3시간 전", S2DateUtil.formatRelativeTime(now.minusHours(3).minusMinutes(1), false));
        assertEquals("2일 후", S2DateUtil.formatRelativeTime(now.plusDays(2).plusHours(1), false));
        assertEquals("1년 전", S2DateUtil.formatRelativeTime(now.minusDays(400), false));
        assertEquals("2 days ago", S2DateUtil.formatRelativeTime(now.minusDays(2).minusHours(1), true));
        assertEquals("1 hour later", S2DateUtil.formatRelativeTime(now.plusHours(1).plusMinutes(5), true));
        assertEquals("soon", S2DateUtil.formatRelativeTime(now.plusMinutes(5), true));
        assertEquals("", S2DateUtil.formatRelativeTime(null, false));
    }

    @Test
    void getValidatedOrMaximumDateFallsBackToTheMaximum() {
        LocalDate max = LocalDate.of(2030, 1, 1);
        assertEquals(LocalDate.of(2024, 2, 29), S2DateUtil.getValidatedOrMaximumDate("2024-02-29", "yyyy-MM-dd", max));
        // 상한 초과·못 읽는 날짜·빈 값은 모두 상한
        assertEquals(max, S2DateUtil.getValidatedOrMaximumDate("2031-01-01", "yyyy-MM-dd", max));
        assertEquals(max, S2DateUtil.getValidatedOrMaximumDate("2023-02-29", "yyyy-MM-dd", max));
        assertEquals(max, S2DateUtil.getValidatedOrMaximumDate("", "yyyy-MM-dd", max));
        assertEquals("2030.01.01", S2DateUtil.getValidatedOrMaximumDateString("x", "yyyy.MM.dd", max));
        assertThrows(NullPointerException.class, () -> S2DateUtil.getValidatedOrMaximumDate("2024-01-01", "yyyy-MM-dd", null));
    }

    @Test
    void parseToOffsetDateTimeHonoursTheThrowFlag() {
        assertEquals(OffsetDateTime.of(2025, 10, 12, 10, 0, 0, 0, ZoneOffset.ofHours(9)),
                S2DateUtil.parseToOffsetDateTime("2025-10-12T10:00:00+09:00", "yyyy-MM-dd'T'HH:mm:ssXXX"));
        assertThrows(DateTimeParseException.class,
                () -> S2DateUtil.parseToOffsetDateTime("2025-10-12T10:00:00", "yyyy-MM-dd'T'HH:mm:ssXXX"));
        assertNull(S2DateUtil.parseToOffsetDateTime("2025-10-12T10:00:00", "yyyy-MM-dd'T'HH:mm:ssXXX", false));
        assertNull(S2DateUtil.parseToOffsetDateTime(null, "yyyy", false));
    }

    @Test
    void blankInputIsReportedLikeInvalidInput() {
        // 빈 값만 다른 예외면 Javadoc 대로 DateTimeParseException·IllegalArgumentException 을 잡는 코드가 놓친다
        for (String blank : new String[] { null, "", "  " }) {
            assertThrows(DateTimeParseException.class, () -> S2DateUtil.parseToLocalDate(blank, "yyyy-MM-dd"));
            assertThrows(DateTimeParseException.class, () -> S2DateUtil.parseToLocalDateTime(blank, "yyyy-MM-dd HH:mm"));
            assertThrows(DateTimeParseException.class, () -> S2DateUtil.parseToOffsetDateTime(blank, "yyyy-MM-dd'T'HH:mm:ssXXX"));
            assertThrows(DateTimeParseException.class, () -> S2DateUtil.compareDates(blank, "2025-10-12", "yyyy-MM-dd"));
            assertThrows(DateTimeParseException.class, () -> S2DateUtil.compareDates("2025-10-12", blank, "yyyy-MM-dd"));
            assertThrows(DateTimeParseException.class, () -> S2DateUtil.compareDates(blank, "yyyy-MM-dd", LocalDateTime.now()));

            assertThrows(IllegalArgumentException.class, () -> S2DateUtil.parseToLocalDate("2025-10-12", blank));
            assertThrows(IllegalArgumentException.class, () -> S2DateUtil.parseToLocalDateTime("2025-10-12 10:00", blank));
            assertThrows(IllegalArgumentException.class, () -> S2DateUtil.parseToOffsetDateTime("2025-10-12T10:00:00+09:00", blank));
            assertThrows(IllegalArgumentException.class, () -> S2DateUtil.compareDates("2025-10-12", "2025-10-12", blank));
            assertThrows(IllegalArgumentException.class, () -> S2DateUtil.compareDates("2025-10-12", blank, LocalDateTime.now()));

            // 예외를 받지 않겠다고 하면 빈 값도 null
            assertNull(S2DateUtil.parseToLocalDate(blank, "yyyy-MM-dd", false));
            assertNull(S2DateUtil.parseToLocalDateTime("2025-10-12 10:00", blank, false));
            assertNull(S2DateUtil.parseToOffsetDateTime(blank, blank, false));
        }
        assertThrows(IllegalArgumentException.class,
                () -> S2DateUtil.compareDates("2025-10-12", "yyyy-MM-dd", (LocalDateTime) null));
    }

    @Test
    void zoneHelpersConvertWithoutChangingTheInstant() {
        LocalDateTime local = LocalDateTime.of(2025, 10, 12, 10, 0);
        assertEquals(OffsetDateTime.of(local, ZoneOffset.ofHours(9)), S2DateUtil.toOffsetDateTime(local, ZoneOffset.ofHours(9)));
        assertEquals(local.atZone(ZoneId.systemDefault()).toOffsetDateTime(), S2DateUtil.toOffsetDateTime(local));
        assertNull(S2DateUtil.toOffsetDateTime(null));

        ZonedDateTime seoul = ZonedDateTime.of(local, ZoneId.of("Asia/Seoul"));
        ZonedDateTime utc = S2DateUtil.convertToZone(seoul, "UTC");
        assertEquals(seoul.toInstant(), utc.toInstant());
        assertEquals(1, utc.getHour());
        assertEquals(seoul, S2DateUtil.convertToZone(seoul, " "));
        assertEquals(ZoneId.of("Asia/Seoul"), S2DateUtil.nowAtZone("Asia/Seoul").getZone());
        assertEquals(ZoneId.systemDefault(), S2DateUtil.nowAtZone(null).getZone());

        assertEquals("2025-10-12 10:00 +09:00", S2DateUtil.toZonedString(seoul, "yyyy-MM-dd HH:mm XXX"));
        assertNull(S2DateUtil.toZonedString(seoul, ""));
        // OffsetDateTime 은 오프셋을 유지하고, 오프셋 기호가 없으면 지역 일시
        OffsetDateTime offset = seoul.toOffsetDateTime();
        assertEquals("2025-10-12T10:00:00+09:00", S2DateUtil.toDateTimeString(offset, "yyyy-MM-dd'T'HH:mm:ssXXX"));
        assertEquals("2025-10-12 10:00", S2DateUtil.toDateTimeString(offset, "yyyy-MM-dd HH:mm"));
        assertNull(S2DateUtil.toDateTimeString(offset, "VV"), "시간대 ID 처럼 OffsetDateTime 에 없는 정보는 null");
    }
}
