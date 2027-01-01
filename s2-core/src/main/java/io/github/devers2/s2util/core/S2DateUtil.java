/**
 * S2Util Library
 *
 * Copyright 2020 - 2027 devers2 (이승수, Daejeon, Korea)
 * Contact: eseungsu.dev@gmail.com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * For more information, please see the LICENSE file in the root directory.
 */
package io.github.devers2.s2util.core;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;

/**
 * Comprehensive date and time utility class for the S2Util library.
 * <p>
 * This utility focuses on the {@code java.time} package (JSR-310), providing
 * a robust interface for parsing, formatting, and manipulating temporal objects
 * ({@link LocalDate}, {@link LocalDateTime}, {@link OffsetDateTime}, {@link ZonedDateTime}).
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * S2Util 라이브러리의 종합 날짜 및 시간 유틸리티 클래스입니다.
 * <p>
 * Java 8 이상에서 제공하는 {@code java.time} 패키지를 효율적으로 다룰 수 있도록 래핑하여 제공합니다.
 * 파싱, 포맷팅, 시간대 변환, 날짜 비교 등 실무에서 빈번하게 발생하는 날짜 처리 로직을 추상화하여 제공합니다.
 * </p>
 *
 * <h3>Key Features (주요 기능)</h3>
 * <ul>
 * <li><b>Type Adaptability:</b> Supports seamless conversion between legacy {@code java.util.Date} /
 * {@code java.sql.Date} and modern {@code java.time} types.</li>
 * <li><b>Timezone Awareness:</b> Advanced support for {@link ZonedDateTime} and {@link OffsetDateTime},
 * including conversion between different geographical zones.</li>
 * <li><b>Reliable Validation:</b> Provides fail-safe parsing with optional exception throwing and
 * "validated or maximum date" fallback logic.</li>
 * <li><b>Relative Time:</b> Formats a time as "3시간 전" or "3 hours ago".</li>
 * </ul>
 *
 * @author devers2
 * @version 1.5
 * @since 1.0
 * @see java.time.format.DateTimeFormatter
 * @see java.time.temporal.Temporal
 */
public class S2DateUtil {

    private static final S2Logger logger = S2LogManager.getLogger(S2DateUtil.class);

    /**
     * Parses text strictly with the pattern and returns the result of the query.
     * <p>
     * {@link ResolverStyle#STRICT} rejects nonexistent dates such as {@code 2024-02-30} or {@code 2023-02-29}
     * instead of silently adjusting them to the last day of the month (the default {@code SMART} behavior).
     * Because {@code yyyy} (year-of-era) resolves under {@code STRICT} only with an era, the era defaults to CE.
     * When the pattern has text fields (AM/PM {@code a}, month names {@code MMM}, day names {@code E}, ...) and
     * the default locale is not English, English is tried after the default locale, so both {@code 오후} and
     * {@code PM} are accepted on a Korean JVM.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 텍스트를 패턴으로 엄격하게 파싱하여 query 결과를 반환합니다.
     * <p>
     * {@link ResolverStyle#STRICT}는 {@code 2024-02-30}, {@code 2023-02-29} 같은 없는 날짜를 그 달의 마지막 날로 조용히
     * 바꾸지 않고(기본값 {@code SMART}의 동작) 거부합니다. {@code STRICT}에서 {@code yyyy}(연호 기준 연도)는 연호가 있어야
     * 해석되므로 연호를 서기(CE)로 기본 지정합니다. 패턴에 문자형 필드(오전/오후 {@code a}, 월 이름 {@code MMM}, 요일
     * {@code E} 등)가 있고 기본 로케일이 영어가 아니면, 기본 로케일 다음에 영어로도 시도하므로 한국어 JVM 에서
     * {@code 오후}와 {@code PM}을 모두 받아들입니다.
     * </p>
     *
     * @param <T>     Result type | 결과 타입
     * @param text    Text to parse | 파싱할 텍스트
     * @param pattern Date/time pattern | 날짜/시간 패턴
     * @param query   Query that builds the result (e.g. {@code LocalDate::from}) | 결과를 만드는 query
     * @return Parsed result | 파싱 결과
     * @throws DateTimeParseException   if the text cannot be parsed | 파싱할 수 없는 경우
     * @throws IllegalArgumentException if the pattern is invalid | 패턴이 잘못된 경우
     */
    private static <T> T parseStrict(String text, String pattern, TemporalQuery<T> query) {
        DateTimeParseException first = null;
        for (DateTimeFormatter formatter : parsingFormatters(pattern)) {
            try {
                return formatter.parse(text, query);
            } catch (DateTimeParseException e) {
                if (first == null) {
                    first = e;
                }
            }
        }
        throw first;
    }

    /**
     * 연·월·일이 다 있지 않은 패턴({@code yyyy-MM}, {@code MM-dd} 등)은 {@link ResolverStyle#STRICT} 도 날짜를 만들지 않아 값의 범위를 보지 않는다
     * (13월·2월 30일이 통과) — 남은 필드의 범위를 여기서 본다.
     */
    private static TemporalAccessor requireValidFields(TemporalAccessor parsed) {
        for (ChronoField field : ChronoField.values()) {
            if (parsed.isSupported(field)) {
                field.checkValidValue(parsed.getLong(field));
            }
        }
        if (parsed.isSupported(IsoFields.QUARTER_OF_YEAR)) {
            IsoFields.QUARTER_OF_YEAR.range().checkValidValue(parsed.getLong(IsoFields.QUARTER_OF_YEAR), IsoFields.QUARTER_OF_YEAR);
        }
        // 연도가 없으면 2월 29일은 있는 날로 본다
        if (parsed.isSupported(ChronoField.MONTH_OF_YEAR) && parsed.isSupported(ChronoField.DAY_OF_MONTH)) {
            MonthDay.of(parsed.get(ChronoField.MONTH_OF_YEAR), parsed.get(ChronoField.DAY_OF_MONTH));
        }
        return parsed;
    }

    /** 빈 입력의 예외. 잘못된 입력과 같은 종류로 알린다 — 빈 패턴은 IllegalArgumentException, 빈 일시는 DateTimeParseException */
    private static RuntimeException blankInput(String pattern) {
        return pattern == null || pattern.isBlank()
                ? new IllegalArgumentException("Pattern must not be blank")
                : new DateTimeParseException("Date-time string must not be blank", "", 0);
    }

    // 따옴표 리터럴을 뺀 패턴에 로케일 의존 문자형 필드가 있는지(오전/오후·월/요일 이름·연호·시간대 이름 등)
    private static final Pattern TEXT_FIELDS = Pattern.compile("[aEGBzvO]|M{3}|L{3}|Q{3}|q{3}|e{3}|c{3}");

    /** 패턴·기본 로케일별 엄격한 파싱 포맷터 목록(기본 로케일, 필요하면 영어)을 캐시하여 반환한다. */
    @SuppressWarnings("unchecked")
    private static List<DateTimeFormatter> parsingFormatters(String pattern) {
        Locale locale = Locale.getDefault();
        String key = locale.toLanguageTag() + '\u0000' + pattern;
        return S2Cache.resolve("s2.cache.date_parsing_formatter", key, String.class, List.class, 256, k -> {
            List<DateTimeFormatter> formatters = new ArrayList<>(2);
            formatters.add(strictFormatter(pattern, locale));
            boolean hasTextFields = TEXT_FIELDS.matcher(pattern.replaceAll("'[^']*'", "")).find();
            if (hasTextFields && !Locale.ENGLISH.getLanguage().equals(locale.getLanguage())) {
                formatters.add(strictFormatter(pattern, Locale.ENGLISH));
            }
            return Optional.of(List.copyOf(formatters));
        }).orElseThrow();
    }

    /** 두 일시 문자열의 비교용 값. 패턴에 시간대·오프셋이 있으면 시점({@code instant})도 담는다(없으면 null) */
    private record ComparableDateTime(LocalDateTime local, java.time.Instant instant) {
        static ComparableDateTime from(java.time.temporal.TemporalAccessor parsed) {
            return new ComparableDateTime(toComparableDateTime(parsed),
                    parsed.isSupported(ChronoField.INSTANT_SECONDS) ? java.time.Instant.from(parsed) : null);
        }

        int compareTo(ComparableDateTime other) {
            // 오프셋이 다르면 지역 시각만으로는 선후를 알 수 없다
            return instant != null && other.instant != null ? instant.compareTo(other.instant) : local.compareTo(other.local);
        }
    }

    /** 비교용: 시간이 있으면 그대로, 날짜만 있으면 그날 00:00 (날짜만 있는 패턴도 비교할 수 있도록) */
    private static LocalDateTime toComparableDateTime(java.time.temporal.TemporalAccessor parsed) {
        return parsed.isSupported(ChronoField.HOUR_OF_DAY) ? LocalDateTime.from(parsed) : LocalDate.from(parsed).atStartOfDay();
    }

    /** 출력용 포맷터(기본 로케일·패턴별 캐시) — 호출마다 패턴을 다시 해석하지 않는다. 잘못된 패턴은 IllegalArgumentException */
    private static DateTimeFormatter formatter(String pattern) {
        Locale locale = Locale.getDefault();
        String key = locale.toLanguageTag() + '\u0000' + pattern;
        return S2Cache.resolve("s2.cache.date_formatting_formatter", key, String.class, DateTimeFormatter.class, 256,
                k -> Optional.of(DateTimeFormatter.ofPattern(pattern, locale))).orElseThrow();
    }

    /** 따옴표 리터럴을 뺀 패턴에 시간대·오프셋 필드(V z O X x Z)가 있는지 */
    private static final Pattern ZONE_FIELDS = Pattern.compile("[VzOXxZ]");

    private static DateTimeFormatter strictFormatter(String pattern, Locale locale) {
        var builder = new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern);
        if (pattern.indexOf('y') >= 0) {
            builder.parseDefaulting(ChronoField.ERA, 1);
        }
        return builder.toFormatter(locale).withResolverStyle(ResolverStyle.STRICT);
    }

    /**
     * Parses a date string into a {@link LocalDate} using the specified pattern.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 날짜 문자열과 패턴을 받아 {@link LocalDate} 객체로 변환합니다.
     *
     * @param dateString The date string to parse | 파싱할 날짜 문자열
     * @param pattern    The format pattern (e.g., "yyyy-MM-dd") | 포맷 패턴 (예: "yyyy-MM-dd")
     * @return The parsed {@link LocalDate} | 파싱된 {@link LocalDate} 객체
     * @throws DateTimeParseException   If the string is blank or invalid | 문자열이 비었거나 잘못된 경우
     * @throws IllegalArgumentException If the pattern is blank or invalid | 패턴이 비었거나 잘못된 경우
     */
    public static LocalDate parseToLocalDate(String dateString, String pattern) throws DateTimeParseException {
        return parseToLocalDate(dateString, pattern, true);
    }

    /**
     * Parses a date string into a {@link LocalDate} using the specified pattern.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 날짜 문자열과 패턴을 받아 {@link LocalDate} 객체로 변환합니다.
     *
     * @param dateString       The date string to parse
     * @param pattern          The format pattern (e.g., "yyyy-MM-dd")
     * @param isThrowException Whether to throw an exception on parse failure
     * @return The parsed {@link LocalDate}, or {@code null} if parsing fails and {@code isThrowException} is false
     * @throws DateTimeParseException   If {@code isThrowException} is true and the string is blank or invalid
     * @throws IllegalArgumentException If {@code isThrowException} is true and the pattern is blank or invalid
     */
    public static LocalDate parseToLocalDate(String dateString, String pattern, boolean isThrowException) {
        LocalDate result = null;

        if (dateString == null || dateString.isBlank() || pattern == null || pattern.isBlank()) {
            // isThrowException=false 면 다른 실패처럼 null (parseToOffsetDateTime 과 같음)
            if (!isThrowException) {
                return null;
            }
            throw blankInput(pattern);
        }

        try {
            result = parseStrict(dateString, pattern, LocalDate::from);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            if (logger.isDebugEnabled()) {
                if (S2Util.isKorean()) {
                    logger.debug("LocalDate 변환에 실패했습니다. 날짜 문자열: {}, 패턴: {}", dateString, pattern);
                } else {
                    logger.debug("Failed to convert to LocalDate. dateString: {}, pattern: {}", dateString, pattern);
                }
            }
            if (isThrowException) {
                throw e;
            }
        }

        return result;
    }

    /**
     * Parses a datetime string into a {@link LocalDateTime} using the specified pattern.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열과 패턴을 받아 {@link LocalDateTime} 객체로 변환합니다.
     *
     * @param dateTimeString The datetime string (requires time components) | 일시 문자열 (시간 정보 포함 필수)
     * @param pattern        The format pattern (e.g., "yyyy-MM-dd HH:mm:ss") | 포맷 패턴 (예: "yyyy-MM-dd HH:mm:ss")
     * @return The parsed {@link LocalDateTime} | 파싱된 {@link LocalDateTime} 객체
     * @throws DateTimeParseException   If the string is blank or invalid | 문자열이 비었거나 잘못된 경우
     * @throws IllegalArgumentException If the pattern is blank or invalid | 패턴이 비었거나 잘못된 경우
     */
    public static LocalDateTime parseToLocalDateTime(String dateTimeString, String pattern)
            throws DateTimeParseException {
        return parseToLocalDateTime(dateTimeString, pattern, true);
    }

    /**
     * Parses a datetime string into a {@link LocalDateTime} with an option to throw exceptions.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열과 패턴을 받아 {@link LocalDateTime} 객체로 변환합니다. (예외 발생 여부 선택 가능)
     *
     * @param dateTimeString   The datetime string
     * @param pattern          The format pattern
     * @param isThrowException Whether to throw an exception on failure
     * @return The parsed {@link LocalDateTime}, or {@code null} if failed and {@code isThrowException} is false
     * @throws DateTimeParseException   If {@code isThrowException} is true and the string is blank or invalid
     * @throws IllegalArgumentException If {@code isThrowException} is true and the pattern is blank or invalid
     */
    public static LocalDateTime parseToLocalDateTime(String dateTimeString, String pattern, boolean isThrowException) {
        LocalDateTime result = null;

        if (dateTimeString == null || dateTimeString.isBlank() || pattern == null || pattern.isBlank()) {
            if (!isThrowException) {
                return null;
            }
            throw blankInput(pattern);
        }
        try {
            result = parseStrict(dateTimeString, pattern, LocalDateTime::from);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            if (logger.isDebugEnabled()) {
                if (S2Util.isKorean()) {
                    logger.debug("LocalDateTime 변환에 실패했습니다. 날짜 문자열: {}, 패턴: {}", dateTimeString, pattern);
                } else {
                    logger.debug("Failed to convert to LocalDateTime. dateTimeString: {}, pattern: {}", dateTimeString,
                            pattern);
                }
            }
            if (isThrowException) {
                throw e;
            }
        }

        return result;
    }

    /**
     * Validates whether a datetime string matches the given pattern.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열이 지정된 패턴에 부합하는 유효한 일시인지 확인합니다.
     *
     * @param dateTimeString The datetime string to validate
     * @param pattern        The format pattern
     * @return {@code true} if valid, {@code false} if the value does not match the pattern or either argument is blank |
     *         유효하면 true, 값이 패턴에 맞지 않거나 인자가 비어 있으면 false
     * @throws IllegalArgumentException If the pattern itself is invalid | 패턴 자체가 잘못된 경우
     */
    public static boolean isValidDate(String dateTimeString, String pattern) {
        try {
            return isValidDate(dateTimeString, pattern, true);
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /**
     * Validates a datetime string with an option to throw exceptions.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열이 유효한 일시인지 확인합니다. (예외 발생 여부 선택 가능)
     *
     * @param dateTimeString   The datetime string
     * @param pattern          The format pattern
     * @param isThrowException Whether to throw an exception on an invalid value or pattern | 값이나 패턴이 잘못되었을 때 예외를 던질지 여부
     * @return {@code true} if valid, {@code false} otherwise
     */
    public static boolean isValidDate(String dateTimeString, String pattern, boolean isThrowException) {
        var result = false;
        if (dateTimeString != null && !dateTimeString.isBlank() && pattern != null && !pattern.isBlank()) {
            try {
                parseStrict(dateTimeString, pattern, S2DateUtil::requireValidFields);
                result = true;
            } catch (DateTimeParseException | IllegalArgumentException e) {
                if (logger.isDebugEnabled()) {
                    if (S2Util.isKorean()) {
                        logger.debug("유효한 일시 여부 확인에 실패했습니다. 날짜 문자열: {}, 패턴: {}", dateTimeString, pattern);
                    } else {
                        logger.debug("Failed to validate date/time. dateTimeString: {}, pattern: {}", dateTimeString,
                                pattern);
                    }
                }
                if (isThrowException) {
                    throw e;
                }
            }
        }
        return result;
    }

    /**
     * Compares two datetime strings based on the given pattern. When the pattern has a zone or an offset
     * ({@code XXX}, {@code VV}, ...), the instants are compared; otherwise the local date and time.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 두 일시 문자열을 비교하여 선후 관계를 확인합니다. 패턴에 시간대·오프셋({@code XXX}, {@code VV} 등)이 있으면 시점으로,
     * 없으면 적힌 일시 그대로 비교합니다.
     *
     * @param dateTimeString          The datetime string to compare
     * @param referenceDateTimeString The reference datetime string
     * @param pattern                 The format pattern
     * @return Negative if earlier, zero if equal, positive if later than reference
     * @throws DateTimeParseException   If either string is blank or invalid | 두 문자열 중 하나라도 비었거나 잘못된 경우
     * @throws IllegalArgumentException If the pattern is blank or invalid | 패턴이 비었거나 잘못된 경우
     */
    public static int compareDates(String dateTimeString, String referenceDateTimeString, String pattern)
            throws DateTimeParseException {
        if (dateTimeString == null || dateTimeString.isBlank() || referenceDateTimeString == null
                || referenceDateTimeString.isBlank() || pattern == null || pattern.isBlank()) {
            throw blankInput(pattern);
        }

        var reference = parseStrict(referenceDateTimeString, pattern, ComparableDateTime::from);
        return parseStrict(dateTimeString, pattern, ComparableDateTime::from).compareTo(reference);
    }

    /**
     * Compares a datetime string against a {@link LocalDateTime} object. The reference has no zone, so a zone or an
     * offset in the string is ignored and the local date and time are compared.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열을 {@link LocalDateTime} 객체와 비교합니다. 기준에 시간대가 없으므로 문자열의 시간대·오프셋은 무시하고 적힌 일시로
     * 비교합니다.
     *
     * @param dateTimeString The datetime string to compare
     * @param pattern        The format pattern
     * @param referenceDate  The reference {@link LocalDateTime} object
     * @return Negative if earlier, zero if equal, positive if later than reference
     * @throws DateTimeParseException   If the string is blank or invalid | 문자열이 비었거나 잘못된 경우
     * @throws IllegalArgumentException If the pattern is blank or invalid, or {@code referenceDate} is null |
     *                                  패턴이 비었거나 잘못된 경우, {@code referenceDate} 가 null 인 경우
     */
    public static int compareDates(String dateTimeString, String pattern, LocalDateTime referenceDate)
            throws DateTimeParseException {
        if (referenceDate == null) {
            throw new IllegalArgumentException("Reference date must not be null");
        }
        if (dateTimeString == null || dateTimeString.isBlank() || pattern == null || pattern.isBlank()) {
            throw blankInput(pattern);
        }

        // 일시 문자열을 LocalDate 객체로 파싱
        var dateToCompare = parseStrict(dateTimeString, pattern, S2DateUtil::toComparableDateTime);

        // LocalDate의 compareTo 메서드를 사용하여 비교
        return dateToCompare.compareTo(referenceDate);
    }

    /**
     * Parses a datetime string with offset into an {@link OffsetDateTime}.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열, 패턴, 시간대 오프셋을 받아 {@link OffsetDateTime} 객체로 변환합니다.
     *
     * <h3>Pattern Examples (패턴 예시)</h3>
     * <ul>
     * <li>{@code yyyy-MM-dd'T'HH:mm:ssXXX} &rarr; {@code 2025-10-12T10:00:00+09:00} (ISO 8601)</li>
     * <li>{@code O}: GMT+9</li>
     * <li>{@code X}: +09, Z (UTC: +00)</li>
     * <li>{@code XXX}: +09:00</li>
     * </ul>
     *
     * @param dateTimeString The datetime string (must include offset)
     * @param pattern        The pattern including offset indicators (O, X, Z)
     *                       yyyy-MM-dd'T'HH:mm:ssXXX → 2025-10-12T10:00:00+09:00 ('T': ISO 8601 국제표준, 'T' 또는 공백으로 날짜와 시간을 구분)
     *                       yyyy-MM-dd HH:mm:ss O → 2025-10-12 10:00:00 GMT+9
     *                       O: GMT+9
     *                       OOOO: GMT+09:00
     *                       X: +09, Z {@code {+09: KST(한국표준시), Z: UTC(+00)}}
     *                       XX: +0900, Z
     *                       XXX: +09:00, Z
     *                       XXXX: +0900, Z
     *                       XXXXX: +09:00, Z
     *                       Z, ZZ, ZZZ: +0900
     *                       ZZZZ: GMT+09:00
     *                       ZZZZZ: +09:00, Z
     * @return The parsed {@link OffsetDateTime}
     * @throws DateTimeParseException   If the string is blank or invalid | 문자열이 비었거나 잘못된 경우
     * @throws IllegalArgumentException If the pattern is blank or invalid | 패턴이 비었거나 잘못된 경우
     */
    public static OffsetDateTime parseToOffsetDateTime(String dateTimeString, String pattern)
            throws DateTimeParseException {
        return parseToOffsetDateTime(dateTimeString, pattern, true);
    }

    /**
     * Parses a datetime string with offset into an {@link OffsetDateTime} with an option to throw exceptions.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열, 패턴, 시간대 오프셋을 받아 {@link OffsetDateTime} 객체로 변환합니다. (예외 발생 여부 선택 가능)
     *
     * @param dateTimeString   The datetime string (must include offset)
     * @param pattern          The pattern including offset indicators (O, X, Z)
     *                         yyyy-MM-dd'T'HH:mm:ssXXX → 2025-10-12T10:00:00+09:00 ('T': ISO 8601 국제표준, 'T' 또는 공백으로 날짜와 시간을 구분)
     *                         yyyy-MM-dd HH:mm:ss O → 2025-10-12 10:00:00 GMT+9
     *                         O: GMT+9
     *                         OOOO: GMT+09:00
     *                         X: +09, Z {@code {+09: KST(한국표준시), Z: UTC(+00)}}
     *                         XX: +0900, Z
     *                         XXX: +09:00, Z
     *                         XXXX: +0900, Z
     *                         XXXXX: +09:00, Z
     *                         Z, ZZ, ZZZ: +0900
     *                         ZZZZ: GMT+09:00
     *                         ZZZZZ: +09:00, Z
     * @param isThrowException Whether to throw an exception on failure
     * @return The parsed {@link OffsetDateTime}, or {@code null} if failed and {@code isThrowException} is false
     * @throws DateTimeParseException   If {@code isThrowException} is true and the string is blank or invalid
     * @throws IllegalArgumentException If {@code isThrowException} is true and the pattern is blank or invalid
     */
    public static OffsetDateTime parseToOffsetDateTime(String dateTimeString, String pattern,
            boolean isThrowException) {
        OffsetDateTime result = null;

        if (dateTimeString == null || dateTimeString.isBlank() || pattern == null || pattern.isBlank()) {
            if (isThrowException) {
                throw blankInput(pattern);
            } else {
                if (logger.isDebugEnabled()) {
                    if (S2Util.isKorean()) {
                        logger.debug("OffsetDateTime 변환에 실패했습니다. 날짜 문자열: {}, 패턴: {}", dateTimeString, pattern);
                    } else {
                        logger.debug("Failed to convert to OffsetDateTime. dateTimeString: {}, pattern: {}",
                                dateTimeString, pattern);
                    }
                }
                return null;
            }
        }

        try {
            result = parseStrict(dateTimeString, pattern, OffsetDateTime::from);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            if (isThrowException) {
                throw e;
            }
        }

        return result;
    }

    /**
     * Converts an {@link OffsetDateTime} to a {@link LocalDateTime} (stripping the offset).
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link OffsetDateTime}에서 오프셋 정보를 제거하고 로컬 시간 부분을 {@link LocalDateTime}으로 반환합니다.
     *
     * @param offsetDateTime The {@link OffsetDateTime} to convert
     * @return The resulting {@link LocalDateTime}
     */
    public static LocalDateTime toLocalDateTime(OffsetDateTime offsetDateTime) {
        if (Objects.isNull(offsetDateTime)) {
            return null;
        }
        return offsetDateTime.toLocalDateTime();
    }

    /**
     * Converts a {@link LocalDateTime} to an {@link OffsetDateTime} by applying the specified offset.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link LocalDateTime}에 지정된 {@link ZoneOffset}을 적용하여 {@link OffsetDateTime}으로 변환합니다.
     *
     * @param localDateTime The {@link LocalDateTime} to convert
     * @param offset        The target {@link ZoneOffset}
     * @return The resulting {@link OffsetDateTime}
     */
    public static OffsetDateTime toOffsetDateTime(LocalDateTime localDateTime, ZoneOffset offset) {
        if (Objects.isNull(localDateTime) || Objects.isNull(offset)) {
            return null;
        }
        // atOffset() 메서드를 사용하여 LocalDateTime에 오프셋 정보를 부여
        return localDateTime.atOffset(offset);
    }

    /**
     * Converts a {@link LocalDateTime} to an {@link OffsetDateTime} using the system's default timezone.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link LocalDateTime}을 현재 시스템의 기본 시간대를 사용하여 {@link OffsetDateTime}으로 변환합니다.
     *
     * @param localDateTime The {@link LocalDateTime} to convert
     * @return The resulting {@link OffsetDateTime}
     */
    public static OffsetDateTime toOffsetDateTime(LocalDateTime localDateTime) {
        if (Objects.isNull(localDateTime)) {
            return null;
        }
        // 시스템 기본 ZoneId
        var systemZone = ZoneId.systemDefault();

        // ZonedDateTime으로 변환 후 오프셋 정보만 추출하여 OffsetDateTime으로 변환
        return localDateTime.atZone(systemZone).toOffsetDateTime();
    }

    /**
     * Formats a {@link LocalDateTime} into a string based on the specified pattern.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link LocalDateTime} 객체를 지정된 패턴의 문자열로 변환합니다.
     *
     * @param localDateTime The {@link LocalDateTime} to format
     * @param pattern       The target format pattern
     * @return The formatted string
     */
    public static String toDateTimeString(LocalDateTime localDateTime, String pattern) {
        if (Objects.isNull(localDateTime) || pattern == null || pattern.isBlank()) {
            return null;
        }
        try {
            return localDateTime.format(formatter(pattern));
        } catch (IllegalArgumentException | DateTimeException e) {
            // 잘못된 패턴, 또는 값에 없는 필드(오프셋 XXX 등 — UnsupportedTemporalTypeException)
            if (logger.isDebugEnabled()) {
                if (S2Util.isKorean()) {
                    logger.debug("LocalDateTime 문자열 변환에 실패했습니다. {}", e.getMessage());
                } else {
                    logger.debug("Failed to convert LocalDateTime to string. {}", e.getMessage());
                }
            }
            return null;
        }
    }

    /**
     * Formats an {@link OffsetDateTime} with the pattern, keeping its offset (no conversion to UTC).
     * Offset symbols in the pattern print the offset; without them the result is the local date and time.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link OffsetDateTime}을 그 오프셋 그대로(UTC 로 바꾸지 않고) 패턴에 맞춰 문자열로 변환합니다.
     * 패턴에 오프셋 기호가 있으면 오프셋을 함께 쓰고, 없으면 지역 일시 문자열이 됩니다.
     *
     * @param offsetDateTime The {@link OffsetDateTime} to format
     * @param pattern        The pattern; offset symbols such as XXX, O and Z are optional
     * @return The formatted string, or {@code null} if the value or pattern is empty or formatting fails
     *         yyyy-MM-dd'T'HH:mm:ssXXX → 2025-10-12T10:00:00+09:00 ('T': ISO 8601 국제표준, 'T' 또는 공백으로 날짜와 시간을 구분)
     *         yyyy-MM-dd HH:mm:ss O → 2025-10-12 10:00:00 GMT+9
     *         O: GMT+9
     *         OOOO: GMT+09:00
     *         X: +09, Z {@code {+09: KST(한국표준시), Z: UTC(+00)}}
     *         XX: +0900, Z
     *         XXX: +09:00, Z
     *         XXXX: +0900, Z
     *         XXXXX: +09:00, Z
     *         Z, ZZ, ZZZ: +0900
     *         ZZZZ: GMT+09:00
     *         ZZZZZ: +09:00, Z
     */
    public static String toDateTimeString(OffsetDateTime offsetDateTime, String pattern) {
        if (Objects.isNull(offsetDateTime) || pattern == null || pattern.isBlank()) {
            return null;
        }
        try {
            return offsetDateTime.format(formatter(pattern));
        } catch (IllegalArgumentException | DateTimeException e) {
            // 패턴 오류 처리 (잘못된 패턴이거나 OffsetDateTime 에 없는 정보를 요구하는 기호(예: 시간대 ID VV)를 쓸 때)
            if (logger.isDebugEnabled()) {
                if (S2Util.isKorean()) {
                    logger.debug("OffsetDateTime 문자열 변환에 실패했습니다. {}", e.getMessage());
                } else {
                    logger.debug("Failed to convert OffsetDateTime to string. {}", e.getMessage());
                }
            }
            return null;
        }
    }

    /**
     * Parses a date string and returns it if valid and not after the maximumDate;
     * otherwise, returns the maximumDate itself.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주어진 날짜 문자열을 파싱하고 유효성을 검사하여, 최대 허용 날짜 이전의 날짜 또는
     * 최대 허용 날짜(Maximum Date)를 반환합니다.
     * <p>
     * 입력값이 비어있거나, 파싱에 실패하거나, 파싱된 날짜가 최대치를 초과한 경우 {@code maximumDate}를 반환합니다.
     * </p>
     *
     * @param dateString  Date string to validate
     * @param pattern     Pattern for parsing (e.g., "yyyy-MM-dd")
     * @param maximumDate The upper limit date to return if validation fails or limit is exceeded
     * @return A valid {@link LocalDate} not exceeding {@code maximumDate}
     * @throws NullPointerException if {@code pattern} or {@code maximumDate} is null
     */
    public static LocalDate getValidatedOrMaximumDate(String dateString, String pattern, LocalDate maximumDate) {
        Objects.requireNonNull(pattern, "pattern must not be null");
        Objects.requireNonNull(maximumDate, "maximumDate must not be null");

        if (dateString == null || dateString.isBlank()) {
            return maximumDate;
        }

        try {
            var date = parseStrict(dateString, pattern, LocalDate::from);

            // 대상 날짜가 최대 허용 날짜 이전이라면 대상 날짜, 이후라면 최대 허용 날짜를 반환한다.
            return date.isAfter(maximumDate) ? maximumDate : date;
        } catch (DateTimeException e) {
            return maximumDate;
        }
    }

    /**
     * Validates and returns the parsed date string, or the {@code maximumDate} if invalid or exceeded.
     * Only the date is kept, so time fields in the pattern are written as 00:00.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주어진 날짜 문자열을 파싱/검증하여, 유효한 날짜 또는 최대 허용 날짜({@code maximumDate})를 패턴 형식으로 반환합니다.
     * 날짜만 다루므로 패턴에 시각이 있으면 00:00 으로 씁니다.
     *
     * @param dateString  The date string to validate
     * @param pattern     The format pattern
     * @param maximumDate The upper limit
     * @return The formatted date string (within the limit)
     */
    public static String getValidatedOrMaximumDateString(String dateString, String pattern, LocalDate maximumDate) {
        var date = getValidatedOrMaximumDate(dateString, pattern, maximumDate);
        return date.atStartOfDay(ZoneId.systemDefault()).format(formatter(pattern)); // 시간대를 붙여 오프셋 패턴(XXX)도 쓸 수 있게
    }

    /**
     * Gets the current time at the specified zone.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 특정 지역의 현재 시간을 {@link ZonedDateTime} 객체로 반환합니다.
     *
     * @param zoneIdStr The zone identifier (e.g., "Asia/Seoul")
     * @return The current {@link ZonedDateTime} for that zone
     */
    public static ZonedDateTime nowAtZone(String zoneIdStr) {
        if (zoneIdStr == null || zoneIdStr.isBlank()) {
            return ZonedDateTime.now(ZoneId.systemDefault());
        }
        return ZonedDateTime.now(ZoneId.of(zoneIdStr));
    }

    /**
     * Converts a {@link ZonedDateTime} to a different timezone while keeping the same instant.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 원본 시점을 유지하면서 대상 지역의 시간으로 변환합니다. (예: 서울 -> 뉴욕)
     *
     * @param source          The original {@link ZonedDateTime}
     * @param targetZoneIdStr The identifier of the target zone
     * @return The converted {@link ZonedDateTime}
     */
    public static ZonedDateTime convertToZone(ZonedDateTime source, String targetZoneIdStr) {
        if (source == null || targetZoneIdStr == null || targetZoneIdStr.isBlank()) {
            return source;
        }
        return source.withZoneSameInstant(ZoneId.of(targetZoneIdStr));
    }

    /**
     * Parses a datetime string into a {@link ZonedDateTime} using a pattern and an optional zone ID.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일시 문자열, 패턴, 지역 ID를 받아 {@link ZonedDateTime} 객체로 변환합니다.
     *
     * @param dateTimeString The datetime string
     * @param pattern        The format pattern
     *                       예시:
     *                       - "yyyy-MM-dd HH:mm:ss" (지역 ID를 별도 인자로 받을 때)
     *                       - "yyyy-MM-dd HH:mm:ss VV" -> 2026-01-03 20:00:00 Asia/Seoul
     *                       - "yyyy-MM-dd HH:mm:ssXXX '['VV']'" -> 2026-01-03 20:00:00+09:00 [Asia/Seoul]
     * @param zoneIdStr      The fallback zone ID if none present in the pattern
     * @return The parsed {@link ZonedDateTime}, or {@code null} if the value cannot be parsed |
     *         변환한 값. 일시를 해석할 수 없으면 {@code null}
     * @throws java.time.DateTimeException If {@code zoneIdStr} is not a known zone | {@code zoneIdStr} 이 없는 지역일 때(오타 등)
     */
    public static ZonedDateTime parseToZonedDateTime(String dateTimeString, String pattern, String zoneIdStr) {
        if (dateTimeString == null || dateTimeString.isBlank() || pattern == null || pattern.isBlank()) {
            return null;
        }

        // 지역 이름의 오타는 값의 문제가 아니므로 null 로 감추지 않는다(convertToZone 과 같음)
        var zoneId = (zoneIdStr == null || zoneIdStr.isBlank()) ? ZoneId.systemDefault() : ZoneId.of(zoneIdStr);
        try {
            // 패턴에 지역 정보(V)나 오프셋 정보가 포함되어 있는지 확인하여 파싱함
            // 따옴표 리터럴('z' 등)은 빼고, 오프셋 x·O 도 시간대 정보로 본다(이전에는 x 를 놓쳐 오프셋을 버리고 zoneId 로 해석)
            if (ZONE_FIELDS.matcher(pattern.replaceAll("'[^']*'", "")).find()) {
                return parseStrict(dateTimeString, pattern, ZonedDateTime::from);
            } else {
                // 시간 정보만 있는 경우 입력받은 zoneId와 결합함
                var localDateTime = parseStrict(dateTimeString, pattern, LocalDateTime::from);
                return ZonedDateTime.of(localDateTime, zoneId);
            }
        } catch (java.time.DateTimeException | IllegalArgumentException e) {
            if (logger.isDebugEnabled()) {
                if (S2Util.isKorean()) {
                    logger.debug("ZonedDateTime 변환에 실패했습니다. 날짜 문자열: {}, 패턴: {}", dateTimeString, pattern);
                } else {
                    logger.debug("Failed to convert to ZonedDateTime. dateTimeString: {}, pattern: {}", dateTimeString,
                            pattern);
                }
            }
            return null;
        }
    }

    /**
     * Formats a {@link ZonedDateTime} into a string based on the specified pattern.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link ZonedDateTime} 객체에 지정된 패턴을 적용하여 문자열로 반환합니다.
     *
     * @param zdt     The {@link ZonedDateTime} to format
     * @param pattern The target pattern
     * @return The formatted string
     */
    public static String toZonedString(ZonedDateTime zdt, String pattern) {
        if (zdt == null || pattern == null || pattern.isBlank()) {
            return null;
        }
        try {
            return zdt.format(formatter(pattern));
        } catch (Exception e) {
            if (logger.isDebugEnabled()) {
                if (S2Util.isKorean()) {
                    logger.debug("ZonedDateTime 문자열 변환에 실패했습니다. {}", e.getMessage());
                } else {
                    logger.debug("Failed to convert ZonedDateTime to string. {}", e.getMessage());
                }
            }
            return null;
        }
    }

    /**
     * Converts an input object to a {@link Temporal} object with the highest possible precision.
     * <p>
     * Prioritization: {@link ZonedDateTime} &gt; {@link OffsetDateTime} &gt; {@link LocalDateTime} &gt;
     * {@link LocalDate} (converted via {@code atStartOfDay()}).
     * A {@link java.util.Date} or {@link java.sql.Timestamp} becomes a {@link ZonedDateTime} in the system time zone
     * (nanoseconds of a Timestamp are kept), a {@link java.sql.Date} the start of its day ({@link LocalDateTime}) and
     * a {@link java.sql.Time} a {@link java.time.LocalTime}.
     * If native types are not matched, an optional custom converter is applied.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 입력된 객체를 분석하여 가능한 가장 높은 정밀도의 {@link Temporal} 객체로 변환합니다.
     * <p>
     * 우선순위: ZonedDateTime &gt; OffsetDateTime &gt; LocalDateTime &gt; LocalDate (00시 변환).
     * {@link java.util.Date}·{@link java.sql.Timestamp}는 시스템 시간대의 ZonedDateTime(Timestamp 의 나노초 유지),
     * {@link java.sql.Date}는 그날 0시(LocalDateTime), {@link java.sql.Time}은 LocalTime 으로 바꿉니다.
     * 기본 타입으로 처리가 안 될 경우, 외부에서 주입된 customConverter를 통해 최종 변환을 시도합니다.
     * </p>
     *
     * @param value           The input object (Date, Temporal, etc.)
     * @param customConverter Optional function for additional conversion logic
     * @return The converted {@link Temporal} object, or {@code null} if failed
     */
    public static Temporal toMaxPrecisionTemporal(Object value, Function<Object, Temporal> customConverter) {
        if (value == null)
            return null;

        // 1. ZonedDateTime: 타임존 정보까지 포함한 최상위 타입
        if (value instanceof ZonedDateTime zdt) {
            return zdt;
        }
        // 2. OffsetDateTime: UTC 오프셋 정보를 포함
        if (value instanceof OffsetDateTime odt) {
            return odt;
        }
        // 3. LocalDateTime: 날짜와 시간 정보를 포함
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        // 4. LocalDate: 날짜만 존재하므로 00시 00분으로 변환
        if (value instanceof LocalDate ld) {
            return ld.atStartOfDay();
        }
        // 5. 기타 Temporal 구현체 처리
        if (value instanceof Temporal t) {
            return t;
        }
        // 6. 옛 날짜 타입. java.sql.Date·Time 은 toInstant() 가 UnsupportedOperationException 이라 먼저 처리
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate().atStartOfDay();
        }
        if (value instanceof java.sql.Time sqlTime) {
            return sqlTime.toLocalTime();
        }
        // java.util.Date·java.sql.Timestamp 는 한 시점 — 시스템 시간대의 ZonedDateTime(Timestamp 는 나노초 유지)
        if (value instanceof java.util.Date date) {
            return date.toInstant().atZone(ZoneId.systemDefault());
        }

        // 사용자 정의 컨버터 시도
        if (customConverter != null) {
            try {
                Object result = customConverter.apply(value);
                // 리턴값이 실제로 Temporal의 구현체인지 최종 확인
                if (result instanceof Temporal t) {
                    return t;
                } else if (result != null) {
                    // 잘못된 타입이 리턴된 경우 로그를 남기고 무시
                    if (logger.isDebugEnabled()) {
                        if (S2Util.isKorean()) {
                            logger.debug("사용자 정의 컨버터가 Temporal이 아닌 타입을 반환했습니다: {}", result.getClass().getName());
                        } else {
                            logger.debug("Custom converter returned a non-Temporal type: {}",
                                    result.getClass().getName());
                        }
                    }
                }
            } catch (Exception e) {
                // 로그 출력 시 경어체를 사용함.
                if (logger.isDebugEnabled()) {
                    if (S2Util.isKorean()) {
                        logger.debug("사용자 정의 컨버터 실행 중 예외가 발생했습니다. 값: {}", value, e);
                    } else {
                        logger.debug("Exception occurred while executing custom converter. value: {}", value, e);
                    }
                }
            }
        }

        return null;
    }

    /**
     * Formats various types of date/time objects into a string using the specified pattern.
     * <p>
     * Supports legacy {@link java.util.Date}, {@link java.sql.Date}, and modern {@code java.time} types.
     * If the input is a string, it attempts to infer the date components based on its length
     * (e.g., 14 chars for yyyyMMddHHmmss). A trailing offset or zone is ignored and the written time is kept; AM/PM is
     * converted to 24 hours. Digits that start with a two-digit year ({@code 240105}) are returned as they are, because the
     * century is unknown.
     * </p>
     * <p>
     * A time-only value ({@link java.time.LocalTime}, {@link java.sql.Time}) can only fill time fields. When the value
     * lacks a field of the pattern (a date in a time, an offset in a {@link LocalDateTime}), the original string
     * representation is returned.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 입력된 객체(Date, LocalDateTime, Number, String 등)를 특정 규격의 문자열로 포맷팅합니다.
     * <p>
     * 레거시 Date 클래스와 최신 Time API를 모두 지원하며, 문자열 입력 시 길이를 분석하여
     * 날짜 성분을 추론(Inference)하는 지능형 기능을 포함합니다. 끝의 오프셋·시간대는 무시하고 적힌 시각을 그대로 쓰며, 오전·오후는
     * 24시간으로 바꿉니다. 두 자리 연도로 시작하는 숫자({@code 240105})는 몇 세기인지 알 수 없어 그대로 돌려줍니다.
     * </p>
     * <p>
     * 시각만 있는 값({@link java.time.LocalTime}, {@link java.sql.Time})은 시각 필드만 채울 수 있습니다. 값에 없는 필드를 패턴이 요구하면
     * (시각 값에 날짜, {@link LocalDateTime} 에 오프셋) 원래 값의 문자열을 돌려줍니다.
     * </p>
     *
     * @param <T>      Type of the input object
     * @param pValue   The date/time object to format
     * @param pPattern The target format pattern (DateTimeFormatter pattern, yyyy 년 MM 월 dd 일 HH 시 mm 분 ss 초 E 요일)
     * @return The formatted date string, or the original string representation if the value cannot be formatted
     * @throws IllegalArgumentException If the pattern is invalid | 패턴이 잘못된 경우
     */
    public static <T> String dateFormat(T pValue, String pPattern) {
        var result = "";

        if (pValue != null) {
            var oriValue = String.valueOf(pValue);

            if (pPattern != null && !pPattern.isBlank()) {
                DateTimeFormatter formatter = formatter(pPattern);
                java.time.temporal.TemporalAccessor temporal = toFormattable(pValue);
                if (temporal != null) {
                    try {
                        result = formatter.format(temporal);
                    } catch (DateTimeException e) {
                        // 값에 없는 필드를 패턴이 요구함 — 아래에서 원래 값을 돌려줌
                        logNotFormatted(oriValue, e);
                    }
                } else {
                    var value = dateDigits(withoutZone(plainText(pValue)));
                    LocalDateTime ldtParsed = null;

                    try {
                        if (value.length() >= 14) {
                            // yyyyMMddHHmmss
                            ldtParsed = LocalDateTime.of(
                                    Integer.parseInt(value.substring(0, 4)),
                                    Integer.parseInt(value.substring(4, 6)),
                                    Integer.parseInt(value.substring(6, 8)),
                                    Integer.parseInt(value.substring(8, 10)),
                                    Integer.parseInt(value.substring(10, 12)),
                                    Integer.parseInt(value.substring(12, 14)));
                        } else if (value.length() >= 12) {
                            // yyyyMMddHHmm
                            ldtParsed = LocalDateTime.of(
                                    Integer.parseInt(value.substring(0, 4)),
                                    Integer.parseInt(value.substring(4, 6)),
                                    Integer.parseInt(value.substring(6, 8)),
                                    Integer.parseInt(value.substring(8, 10)),
                                    Integer.parseInt(value.substring(10, 12)), 0);
                        } else if (value.length() >= 10) {
                            // yyyyMMddHH
                            ldtParsed = LocalDateTime.of(
                                    Integer.parseInt(value.substring(0, 4)),
                                    Integer.parseInt(value.substring(4, 6)),
                                    Integer.parseInt(value.substring(6, 8)),
                                    Integer.parseInt(value.substring(8, 10)), 0, 0);
                        } else if (value.length() >= 8) {
                            // yyyyMMdd
                            ldtParsed = LocalDateTime.of(
                                    Integer.parseInt(value.substring(0, 4)),
                                    Integer.parseInt(value.substring(4, 6)),
                                    Integer.parseInt(value.substring(6, 8)), 0, 0, 0);
                        } else if (value.length() >= 6) {
                            // yyyyMM
                            ldtParsed = LocalDateTime.of(
                                    Integer.parseInt(value.substring(0, 4)),
                                    Integer.parseInt(value.substring(4, 6)), 1, 0, 0, 0);
                        }

                        if (ldtParsed != null) {
                            if (value.length() >= 10) {
                                ldtParsed = to24Hour(ldtParsed, oriValue);
                            }
                            result = ldtParsed.format(formatter);
                        }
                    } catch (Exception e) {
                        // The original value is returned below | 아래에서 원래 값을 돌려줌
                        logNotFormatted(oriValue, e);
                    }
                }
            }

            if (result == null || result.isBlank()) {
                result = oriValue;
            }
        }

        return result;
    }

    /** 날짜·시각 객체를 포맷터에 줄 값으로 바꾼다. 문자열·숫자 등 날짜 타입이 아니면 null */
    private static java.time.temporal.TemporalAccessor toFormattable(Object value) {
        if (value instanceof java.time.Instant instant) {
            // 시각(Instant)은 시스템 시간대의 일시로 보여 준다(이전에는 UTC 문자열의 숫자를 그대로 읽어 9시간 어긋남)
            return instant.atZone(ZoneId.systemDefault());
        }
        if (value instanceof LocalDate ld) {
            return ld.atStartOfDay(); // 시각 패턴이 있으면 00:00 (java.sql.Date 와 같음)
        }
        if (value instanceof java.time.YearMonth ym) {
            return ym.atDay(1).atStartOfDay(); // 문자열 "2024-05" 와 같이 1일
        }
        if (value instanceof java.time.temporal.TemporalAccessor temporal) {
            return temporal; // ZonedDateTime·OffsetDateTime 은 자기 시간대·오프셋 그대로
        }
        // java.sql.Date·Time 은 toInstant() 가 UnsupportedOperationException 이라 먼저 처리
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate().atStartOfDay();
        }
        if (value instanceof java.sql.Time sqlTime) {
            return sqlTime.toLocalTime();
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant().atZone(ZoneId.systemDefault());
        }
        if (value instanceof java.util.Calendar calendar) {
            return calendar.toInstant().atZone(calendar.getTimeZone().toZoneId());
        }
        return null;
    }

    private static void logNotFormatted(String value, Exception e) {
        if (logger.isDebugEnabled()) {
            if (S2Util.isKorean()) {
                logger.debug("날짜로 해석하지 못해 원래 값을 돌려줍니다: {} ({})", value, e.getMessage());
            } else {
                logger.debug("Not a date; returning the original value: {} ({})", value, e.getMessage());
            }
        }
    }

    /** 지수 표기({@code 2.0240115E7})를 푼 글자. 숫자가 아니면 그대로 */
    private static String plainText(Object value) {
        if (value instanceof Double d && Double.isFinite(d)) {
            return new java.math.BigDecimal(d).toPlainString();
        }
        return value instanceof java.math.BigDecimal number ? number.toPlainString() : String.valueOf(value);
    }

    /**
     * 끝에 붙은 오프셋. {@code +09:00} 은 날짜 바로 뒤에서도 오프셋이지만, {@code -05} 는 날짜의 구분 기호일 수 있어 시각 뒤에서만
     * 오프셋으로 본다
     */
    private static final Pattern OFFSET_SUFFIX = Pattern.compile("(?:(?<=\\d)\\s?(?:GMT|UTC)?\\+"
            + "|(?<=:\\d{2}|:\\d{2}[.,]\\d{1,9}|T\\d{4}|T\\d{6})\\s?(?:GMT|UTC)?-)\\d{1,2}(?::?\\d{2})?$");

    /** 끝의 오프셋과 {@code [지역]} 을 뗀다 — 그 숫자를 초나 시각으로 읽지 않게. 적힌 일시는 바꾸지 않는다 */
    private static String withoutZone(String text) {
        String trimmed = text.strip();
        int region = trimmed.endsWith("]") ? trimmed.lastIndexOf('[') : -1;
        return OFFSET_SUFFIX.matcher(region > 0 ? trimmed.substring(0, region).strip() : trimmed).replaceFirst("");
    }

    /** 12시간 표기의 오전·오후. 그룹 1 이 있으면 오후 */
    private static final Pattern AM_PM = Pattern
            .compile("(오후|(?<![A-Za-z])[Pp]\\.?[Mm](?![A-Za-z]))|오전|(?<![A-Za-z])[Aa]\\.?[Mm](?![A-Za-z])");

    /** 오전·오후가 적혀 있으면 24시간으로 바꾼다. 이미 24시간 표기({@code 오후 15:30})면 그대로 둔다 */
    private static LocalDateTime to24Hour(LocalDateTime parsed, String text) {
        var amPm = AM_PM.matcher(text);
        if (!amPm.find()) {
            return parsed;
        }
        int hour = parsed.getHour();
        if (amPm.group(1) != null) {
            return hour < 12 ? parsed.withHour(hour + 12) : parsed;
        }
        return hour == 12 ? parsed.withHour(0) : parsed;
    }

    /**
     * 날짜 문자열에서 숫자만 이어 붙인다. {@code 2024-1-5 9:30} 처럼 연·월·일이 나뉘어 있으면 홀수 자리 마디 앞에 0 을 채운다 —
     * 그대로 이으면 자리가 밀려 다른 날짜가 된다(2024-1-15 → 2024-11-5, 20240105 1:30 → 13시).
     * 연도로 시작하지 않거나({@code 24-01-05}, {@code 240105}, {@code 10:30:05}) 자리를 정할 수 없으면 빈 문자열을 돌려준다.
     */
    private static String dateDigits(String text) {
        List<String> parts = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            int start = i;
            while (i < text.length() && text.charAt(i) >= '0' && text.charAt(i) <= '9') {
                i++;
            }
            if (i == start) {
                i++;
            } else {
                parts.add(text.substring(start, i));
            }
        }
        if (parts.size() <= 1) {
            String digits = String.join("", parts);
            return startsWithTwoDigitYear(digits) ? "" : digits;
        }
        int year = parts.get(0).length();
        boolean separated = year == 4 && parts.size() >= 3 && parts.get(1).length() <= 2 && parts.get(2).length() <= 2;
        boolean dateFirst = separated || year >= 8 && year % 2 == 0;
        // 2024-12, 2024-0115, 202401-15 처럼 일부가 붙어 있는 표기. 24-01-05, 240105 10:30 은 연도를 알 수 없다
        boolean partlyJoined = year == 4 || year == 6 && parts.size() == 2;
        if (!dateFirst && !partlyJoined) {
            return "";
        }
        StringBuilder digits = new StringBuilder(text.length() + 4);
        for (String part : parts) {
            if (part.length() % 2 == 1) {
                if (!dateFirst) {
                    return "";
                }
                digits.append('0');
            }
            digits.append(part);
        }
        return digits.toString();
    }

    /** 두 자리 연도로 시작하는 숫자({@code 240105}, {@code 9001051030})로 보이는지. 앞 네 자리를 연도로 읽으면 2401년이 된다 */
    private static boolean startsWithTwoDigitYear(String digits) {
        int length = digits.length();
        if (length != 6 && length != 10 && length != 12) {
            return false;
        }
        int year = Integer.parseInt(digits.substring(0, 4));
        int month = Integer.parseInt(digits.substring(2, 4));
        int day = Integer.parseInt(digits.substring(4, 6));
        return (year < 1900 || year > 2099) && month >= 1 && month <= 12 && day >= 1 && day <= 31;
    }

    /**
     * Converts the time difference between the target and now into a human-readable relative string.
     * Maintains the 'day' unit up to 364 days and switches to the 'year' unit starting from 365 days.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 입력된 시간을 현재와 비교하여 언어 설정에 맞는 상대적 시간 문자열을 반환합니다.
     * 364일까지는 일 단위를 유지하며, 365일부터 년 단위로 전환합니다.
     *
     * @param target    The target LocalDateTime to compare with now
     * @param isEnglish Whether to return the result in English
     * @return Formatted relative time string
     */
    public static String formatRelativeTime(LocalDateTime target, boolean isEnglish) {
        if (target == null)
            return "";

        LocalDateTime now = LocalDateTime.now();
        boolean isPast = target.isBefore(now);

        // 1. 년 단위 체크 (365일 기준)
        long totalDays = Math.abs(ChronoUnit.DAYS.between(now, target));
        if (totalDays >= 365) {
            return getFormattedText(totalDays / 365, "년", "year", isPast, isEnglish);
        }

        // 2. 일 단위 체크 (1일 ~ 364일)
        if (totalDays > 0) {
            return getFormattedText(totalDays, "일", "day", isPast, isEnglish);
        }

        // 3. 시간 단위 체크
        long totalHours = Math.abs(ChronoUnit.HOURS.between(now, target));
        if (totalHours > 0) {
            return getFormattedText(totalHours, "시간", "hour", isPast, isEnglish);
        }

        // 4. 분 단위 특수 로직 (10분/30분 구간화)
        long mins = Math.abs(ChronoUnit.MINUTES.between(now, target));
        String suffix = isPast ? (isEnglish ? " ago" : " 전") : (isEnglish ? " later" : " 후");

        if (mins >= 30) {
            return "30" + (isEnglish ? " minutes" : "분") + suffix;
        }
        if (mins >= 10) {
            return "10" + (isEnglish ? " minutes" : "분") + suffix;
        }

        // 5. 아주 짧은 시간
        if (isEnglish) {
            return isPast ? "just now" : "soon";
        }
        return isPast ? "방금 전" : "잠시 후";
    }

    /**
     * Assembles the numeric value and unit into a final string based on the language.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 수치와 단위를 조합하여 최종 문자열을 생성합니다.
     *
     * @param value     The time difference value
     * @param korUnit   The time unit in Korean
     * @param engUnit   The time unit in English
     * @param isPast    Whether the time is in the past
     * @param isEnglish Whether to format in English
     * @return Assembled string
     */
    private static String getFormattedText(long value, String korUnit, String engUnit, boolean isPast,
            boolean isEnglish) {
        if (isEnglish) {
            String unit = value > 1 ? engUnit + "s" : engUnit;
            String suffix = isPast ? " ago" : " later";
            return value + " " + unit + suffix;
        } else {
            String suffix = isPast ? " 전" : " 후";
            return value + korUnit + suffix;
        }
    }

}
