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
package io.github.devers2.s2util.validation;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.devers2.s2util.core.S2Cache;
import io.github.devers2.s2util.core.S2StringUtil;
import io.github.devers2.s2util.core.S2Util;
import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;

/**
 * Represents a single evaluation rule for field validation.
 * <p>
 * This class encapsulates the validation logic for a specific {@link S2RuleType}.
 * It stores the criterion (check value) and provides customized error message
 * mapping per language.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 필드별 개별 검증 규칙을 관리하는 객체입니다.
 * <p>
 * 특정 {@link S2RuleType}에 대한 구체적인 검증 로직을 포함합니다. 검증의 기준이 되는 값({@code checkValue})을
 * 저장하며, 언어별로 사용자 정의 에러 메시지를 설정할 수 있는 기능을 제공합니다.
 * </p>
 *
 * <h3>Message Resolution Priority (메시지 결정 우선순위)</h3>
 * When a validation failure occurs, the error message is resolved in the following order:
 * <ol>
 * <li><b>Explicit Key:</b> A key given with {@code rule(type, value, key)}, found in the message resolver or
 * {@link S2Validator#setValidationBundle(String) bundle}.</li>
 * <li><b>Local Template:</b> A template set for the request language ({@code message(template, locale)}, {@code ko}, {@code en}).</li>
 * <li><b>Default Template:</b> A language-independent template set with {@code message(template)}.</li>
 * <li><b>Default Locale Template:</b> A template set for the default locale's language.</li>
 * <li><b>Built-in Key:</b> The rule type's key ({@code valid.err.required} etc.) found in the message resolver or bundle.</li>
 * <li><b>System Default:</b> The built-in template defined in {@link S2RuleType}.</li>
 * </ol>
 * A template set on the rule wins over the built-in key, so an application-wide {@code valid.err.*} message does not
 * override per-rule messages.
 * <p>
 * 우선순위: 명시 키(번들) → 요청 언어 템플릿 → 언어 무관 템플릿 → 기본 로케일 템플릿 → 내장 키(번들) → 내장 템플릿. 규칙에 직접 단 메시지가
 * 내장 키보다 우선하므로 앱 전체의 {@code valid.err.*} 메시지가 규칙별 메시지를 덮지 않습니다.
 * </p>
 *
 * @author devers2
 * @version 1.5
 * @since 1.0
 * @see S2RuleType
 * @see S2Field
 */
public class S2Rule implements S2RuleMessageStep {

    private static final S2Logger logger = S2LogManager.getLogger(S2Rule.class);

    /** Plain decimal number notation shared with the client validator | 클라이언트 검증기와 공유하는 일반 십진 숫자 표기 */
    private static final Pattern NUMERIC_PATTERN = Pattern
            .compile("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?");

    /** 숫자로 읽는 문자열의 최대 길이. 자릿수가 많으면 BigDecimal 변환이 제곱 시간이라 그보다 길면 숫자로 보지 않는다(브라우저도 같음). */
    private static final int MAX_NUMBER_TEXT = 1000;

    /** 이메일의 최대 길이(로컬 64 + @ + 도메인 255). 긴 입력은 정규식에서 스택이 넘친다(브라우저도 같은 상한). */
    private static final int MAX_EMAIL_TEXT = 320;

    private static final Pattern JUMIN_DIGITS = Pattern.compile("[0-9]{13}");

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");



    /** Validation rule type identifier */
    private final S2RuleType ruleType;
    /** The evaluation criterion (e.g., min/max length, regex pattern) */
    private final Object checkValue;

    /** 형식 규칙의 정규식(그 밖의 규칙은 null). */
    private final Pattern pattern;
    /** Storage key for the language-independent default template ({@code message(String)}) | 언어 구분 없는 기본 템플릿({@code message(String)})의 저장 키 */
    static final String ANY_LANGUAGE = "*";

    /** Error message templates mapped by language (e.g., "ko", "en") */
    private final Map<String, String> messageTemplates = new LinkedHashMap<>();
    /** Custom property key for localized error message resolution */
    private String errorMessageKey;

    /** Static singleton instance for mandatory input checks (reused to reduce GC) */
    private static final S2Rule REQUIRED = new S2Rule(S2RuleType.REQUIRED);

    static {
        // 공유 싱글턴이므로 메시지를 바꿀 수 없게 함 (한 번의 storeMessage 가 JVM 전체의 암묵 필수 메시지를 바꾸던 문제)
        REQUIRED.shared = true;
    }

    /** Whether this is the shared {@link #required()} instance, which must not be modified | 수정하면 안 되는 공유 {@link #required()} 인스턴스인지 */
    private boolean shared;

    /** 이 규칙이 든 검증기(필드에 넣을 때 정해짐) — build() 뒤에는 규칙 객체를 꺼내도 바꿀 수 없게 한다 */
    S2Validator<?> owner;

    /** The field this rule belongs to, or null if the rule was created on its own | 이 규칙이 든 필드(따로 만든 규칙이면 null) */
    S2Field<?> field;

    /**
     * Constructs a new rule with the specified type.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 지정된 검증 타입으로 새로운 규칙을 생성합니다.
     *
     * @param ruleType The type of validation (e.g., REQUIRED, EMAIL) | 검증 타입 (예: REQUIRED, EMAIL)
     */
    public S2Rule(S2RuleType ruleType) {
        this(ruleType, null, null);
    }

    /**
     * Constructs a new rule with the specified type and criterion.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 지정된 검증 타입과 기준값을 사용하여 새로운 규칙을 생성합니다.
     *
     * @param ruleType   The type of validation | 검증 타입
     * @param checkValue The criterion value (e.g., regular expression, length) | 검증 기준값 (예: 정규식, 길이 등)
     */
    public S2Rule(S2RuleType ruleType, Object checkValue) {
        this(ruleType, checkValue, null);
    }

    /**
     * Constructs a new rule with type, criterion, and custom message key.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 검증 타입, 기준값, 그리고 개별적으로 재정의할 에러 메시지 키를 사용하여 규칙을 생성합니다.
     *
     * @param ruleType        The type of validation | 검증 타입
     * @param checkValue      The criterion value | 검증 기준값
     * @param errorMessageKey Custom property key for error message lookup | 에러 메시지 조회를 위한 커스텀 프로퍼티 키
     */
    public S2Rule(S2RuleType ruleType, Object checkValue, String errorMessageKey) {
        if (ruleType == null) {
            throw new IllegalArgumentException("[S2Rule] ruleType cannot be null.");
        }
        // NESTED/EACH는 메시지 템플릿에 {1}이 없어 아래 템플릿 기반 검사망을 피해가지만, 하위 S2Validator가
        // checkValue로 반드시 필요하므로 별도로 명시함 | NESTED/EACH have no "{1}" in their message
        // templates so the template-based check below misses them, but a sub-S2Validator is functionally
        // required as checkValue, so it is checked explicitly.
        if ((ruleType == S2RuleType.REGEX
                || ruleType == S2RuleType.NESTED
                || ruleType == S2RuleType.EACH
                || (ruleType.getErrorMessageTemplate(null) != null
                        && ruleType.getErrorMessageTemplate(null).contains("{1"))) // {1} 또는 조사가 붙은 {1|이}
                && S2Util.isEmpty(checkValue)) {
            throw new IllegalArgumentException("[S2Rule] checkValue cannot be null.");
        }
        // 검증기가 아닌 값은 서버·브라우저 모두 조용히 무검증이 되므로 만들 때 거부한다(.build() 를 빠뜨린 체인 등)
        if ((ruleType == S2RuleType.NESTED || ruleType == S2RuleType.EACH) && !(checkValue instanceof S2Validator<?>)) {
            throw new IllegalArgumentException("[S2Rule] " + ruleType + " requires an S2Validator (did you forget .build()?), but was: "
                    + checkValue.getClass().getName());
        }
        // 기준값은 비교할 필드의 이름이다. 날짜를 주면 그런 이름의 필드가 없어 조용히 통과한다
        if ((ruleType == S2RuleType.DATE_AFTER || ruleType == S2RuleType.DATE_BEFORE)
                && (checkValue instanceof Temporal || momentOf(checkValue) != null)) {
            throw new IllegalArgumentException("[S2Rule] " + ruleType + " requires the name of the field to compare with, but was a date: "
                    + checkValue);
        }
        // 플래그는 브라우저로 옮길 수 없어 양쪽 판정이 달라진다
        if (ruleType == S2RuleType.REGEX && checkValue instanceof Pattern regex && regex.flags() != 0) {
            throw new IllegalArgumentException("[S2Rule] REGEX does not support Pattern flags (write them into the expression, "
                    + "such as [A-Za-z] for CASE_INSENSITIVE), but was: " + regex + " with flags " + regex.flags());
        }
        rejectUnusedCriterion(ruleType, checkValue);
        validateNumericCriterion(ruleType, checkValue);
        this.pattern = compilePattern(ruleType, checkValue);

        this.ruleType = ruleType;
        this.checkValue = checkValue;
        // Use custom key if provided; otherwise fallback to the default key for the rule type
        this.errorMessageKey = errorMessageKey != null && !errorMessageKey.isBlank() ? errorMessageKey
                : ruleType.getErrorMessageKey();
    }

    /**
     * Stores a custom message template for a specific language.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 특정 언어와 그에 해당하는 에러 메시지 템플릿을 저장합니다.
     *
     * @param language Language code (e.g., "ko", "en") | 언어 코드 (예: "ko", "en")
     * @param template Message template (e.g., "{0} is required.") | 메시지 템플릿 (예: "{0|은} 필수 입력 항목입니다.")
     * @return This rule instance for chaining | 체이닝을 위한 현재 규칙 인스턴스
     * @throws IllegalStateException if the validator that owns this rule has been built | 이 규칙이 든 검증기가 이미 build() 된 경우
     */
    @Override
    public S2RuleMessageStep storeMessage(String language, String template) {
        if (shared) {
            throw new UnsupportedOperationException(
                    "S2Rule.required() is shared and cannot be modified; create new S2Rule(S2RuleType.REQUIRED) instead.");
        }
        if (owner != null) {
            owner.ensureNotBuilt();
        }
        if (ruleType == S2RuleType.NESTED || ruleType == S2RuleType.EACH) {
            if (S2Util.isKorean()) {
                logger.warn("{} 규칙에 단 메시지는 쓰이지 않습니다. 오류는 하위 검증기의 필드마다 나오므로 그쪽 규칙에 다십시오: {}", ruleType, template);
            } else {
                logger.warn("The message set on a {} rule is not used: errors are reported per field of the sub-validator, so set it "
                        + "on those rules: {}", ruleType, template);
            }
        }
        if (language != null && !language.isBlank() && template != null) {
            this.messageTemplates.put(language, template);
        }
        return this;
    }

    /**
     * Returns a singleton {@code REQUIRED} rule instance.
     * <p>
     * <b>Performance Tip:</b> Since "Required" check is the most frequent operation,
     * this method returns a pre-allocated static instance to minimize GC overhead.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 필수 입력 검증을 위한 정적 {@code S2Rule} 인스턴스를 반환합니다.
     * <p>
     * 빈번하게 발생하는 필수 체크 작업 시 객체 생성 오버헤드를 제거하기 위해 정적 싱글톤 인스턴스를 재사용합니다.
     * </p>
     *
     * The instance is shared, so {@code storeMessage} on it throws {@link UnsupportedOperationException}; create a new
     * rule to customize messages. | 공유 인스턴스라 {@code storeMessage}를 호출하면 {@link UnsupportedOperationException}이 발생합니다. 메시지를
     * 바꾸려면 새 규칙을 만드십시오.
     *
     * @return The singleton {@link S2RuleType#REQUIRED} rule | 필수 입력 검증용 싱글톤 규칙 인스턴스
     */
    public static S2Rule required() {
        return REQUIRED;
    }

    /**
     * Executes the validation logic for this rule against the provided value.
     * <p>
     * This method handles diverse validation logic including numeric ranges,
     * regex patterns (via {@link S2Cache}), date comparisons, and specialized
     * Korean identifiers (Resident Registration Number).
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주어진 값에 대해 현재 규칙의 유효성 검증 로직을 실행합니다.
     * <p>
     * 숫자 범위, 정규식 패턴(S2Cache 활용), 날짜 비교, 한글 전용 식별자(주민번호 등)를 포함한
     * 20여 종 이상의 검증 알고리즘을 지원합니다.
     * </p>
     *
     * @param value  The individual value to validate | 검증할 개별 값
     * @param target The root target object (allowing cross-field validation) | 루트 대상 객체 (필드 간 상관관계 검증용)
     * @return {@code true} if valid | 유효한 경우 true
     */
    public boolean isValid(Object value, Object target) {
        return isValid(value, target, null);
    }

    /**
     * Executes the validation logic for this rule against the provided value with root context support.
     * <p>
     * When validating items within collections (e.g. wildcard {@code "items[].field"}), {@code target}
     * represents the individual collection element, while {@code rootTarget} represents the top-level
     * target object. This allows cross-field comparisons against both sibling fields in the same row
     * and global fields in the root object.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 루트 컨텍스트를 지원하여 주어진 값에 대해 현재 규칙의 유효성 검증 로직을 실행합니다.
     * <p>
     * 컬렉션 내부 아이템(예: 와일드카드 {@code "items[].field"}) 검증 시, {@code target}은 개별
     * 행(아이템) 객체를 나타내고 {@code rootTarget}은 최상위 루트 객체를 나타냅니다.
     * 이를 통해 같은 행 내부의 형제 필드뿐만 아니라 루트 객체의 전역 필드와의 교차 검증도 지원합니다.
     * </p>
     *
     * @param value      The individual value to validate | 검증할 개별 값
     * @param target     The current target object (row item or root object) | 현재 대상 객체 (행 아이템 또는 루트 객체)
     * @param rootTarget The top-level root target object (or {@code null}) | 최상위 루트 대상 객체 (또는 null)
     * @return {@code true} if valid | 유효한 경우 true
     */
    public boolean isValid(Object value, Object target, Object rootTarget) {
        return isValidIn(value, target, rootTarget != null ? List.of(rootTarget) : List.of());
    }

    /**
     * Validates with a chain of outer objects used to resolve cross-field targets.
     * <p>
     * A target field is looked up in {@code target} first (and, for wildcard references, relative to it), then in each
     * outer object in order (nearest first, e.g. the row's parent object, then the root). This is the same order the
     * client uses (row → nested prefix → root).
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 필드 간 비교 대상을 찾기 위한 바깥 객체 체인과 함께 검증합니다.
     * <p>
     * 대상 필드는 먼저 {@code target}에서(와일드카드 참조는 그 기준 상대 경로로도), 그다음 바깥 객체들에서 가까운 순서로(예: 행의 부모 객체, 그다음 루트)
     * 찾습니다. 클라이언트와 같은 순서(행 → 중첩 접두사 → 루트)입니다.
     * </p>
     *
     * @param value        The value to validate | 검증할 값
     * @param target       The object that holds the value | 값을 가진 객체
     * @param outerTargets Outer objects, nearest first | 가까운 순서의 바깥 객체들
     * @return {@code true} if valid | 유효하면 true
     */
    boolean isValidIn(Object value, Object target, List<Object> outerTargets) {
        // 앞뒤 공백을 뺀 값으로 판정하되, 상한 규칙(LENGTH·MAX_LENGTH·MAX_BYTE)은 실제로 저장될 원래 값으로 판정 (공백으로 상한 우회 방지)
        // 올린 파일은 브라우저가 검사한 것과 같은 파일 이름으로 판정한다
        Object rawValue = S2UploadedFile.nameOf(unwrapOptional(value));
        return evaluate(trimIfString(rawValue), rawValue, target, outerTargets);
    }

    private boolean evaluate(Object value, Object rawValue, Object target, List<Object> outerTargets) {
        // 여러 값(컬렉션·배열: 다중 선택, String[] 파라미터)은 toString 이 아니라 요소별로 판정 (클라이언트와 같음)
        List<Object> elements = multiValues(value);
        if (elements != null && ruleType != S2RuleType.ASSERT_TRUE && ruleType != S2RuleType.ASSERT_FALSE) {
            List<Object> present = elements.stream().filter(e -> S2Util.isNotEmpty(trimIfString(e))).toList();
            if (ruleType == S2RuleType.REQUIRED) {
                // 빈 값이 아닌 요소가 하나라도 있어야 값이 있는 것
                return !present.isEmpty();
            }
            if (ELEMENT_WISE.contains(ruleType)) {
                // 공백만인 요소도 상한 규칙은 원래 길이로 판정하므로 null 이 아닌 모든 요소를 본다(빈 요소는 아래 빈 값 분기에서 통과)
                return elements.stream().filter(java.util.Objects::nonNull)
                        .allMatch(e -> evaluate(trimIfString(e), e, target, outerTargets));
            }
            if (present.isEmpty()) {
                // 빈 요소만 들었어도 개수는 그대로다 — 빈 값을 여러 개 보내 상한을 넘기는 것을 막는다
                return ruleType != S2RuleType.MAX_SIZE || elements.size() <= toIntCriterion(checkValue);
            }
        }
        if (ruleType == S2RuleType.REQUIRED) {
            // 가장 자주 검사하는 필수 입력 체크 부터 한다.
            return S2Util.isNotEmpty(value);
        } else if (ruleType == S2RuleType.ASSERT_TRUE) {
            return isTrue(value);
        } else if (ruleType == S2RuleType.ASSERT_FALSE) {
            return isFalse(value);
        } else if (S2Util.isEmpty(value)) {
            // 필수 입력 체크가 아닐 때 값이 없으면 유효하다. 단 공백만인 문자열은 그대로 저장될 수 있으므로
            // 상한 규칙(LENGTH·MAX_LENGTH·MAX_BYTE)은 원래 길이가 기준을 넘는지 본다(공백으로 상한 우회 방지)
            return withinUpperLimitWhenBlank(rawValue);
        }

        return switch (ruleType) {
            case LENGTH -> {
                var targetValue = textOf(rawValue);
                var length = toIntCriterion(checkValue);
                yield targetValue.length() == length;
            }
            case MIN_LENGTH -> {
                var targetValue = textOf(value);
                var minLength = toIntCriterion(checkValue);
                yield targetValue.length() >= minLength;
            }
            case MAX_LENGTH -> {
                var targetValue = textOf(rawValue);
                var maxLength = toIntCriterion(checkValue);
                yield targetValue.length() <= maxLength;
            }
            case MIN_BYTE -> {
                // Count UTF-8 bytes regardless of the platform charset, same as the client (Blob size). | 플랫폼 문자셋과 무관하게 클라이언트(Blob size)와 같은 UTF-8 바이트 수로 계산
                var targetValue = textOf(value);
                var minByte = toIntCriterion(checkValue);
                yield targetValue.getBytes(StandardCharsets.UTF_8).length >= minByte;
            }
            case MAX_BYTE -> {
                var targetValue = textOf(rawValue);
                var maxByte = toIntCriterion(checkValue);
                yield targetValue.getBytes(StandardCharsets.UTF_8).length <= maxByte;
            }
            case MIN_SIZE -> sizeOf(value) >= toIntCriterion(checkValue);
            case MAX_SIZE -> sizeOf(value) <= toIntCriterion(checkValue);
            case MIN_VALUE -> {
                // 정확한 십진 비교(double 은 유효숫자 15~16자리를 넘으면 다른 값을 같게 봄) — 브라우저도 같은 방식
                BigDecimal numVal = toDecimal(value);
                BigDecimal numCheck = toDecimal(checkValue);
                yield numVal != null && numCheck != null && numVal.compareTo(numCheck) >= 0;
            }
            case MAX_VALUE -> {
                BigDecimal numVal = toDecimal(value);
                BigDecimal numCheck = toDecimal(checkValue);
                yield numVal != null && numCheck != null && numVal.compareTo(numCheck) <= 0;
            }
            case REGEX, NUMBER, TEXT_INTACT, TEXT_COMBINE, MPHONE_NO, TEL_NO, INTERNATIONAL_TEL_NO, EMAIL, ZIP,
                    LOGIN_ID, PASSWORD, PASSWORD_ANSWR, NWINO -> {
                String text = textOf(value);
                yield (ruleType != S2RuleType.EMAIL || text.length() <= MAX_EMAIL_TEXT) && pattern.matcher(text).matches();
            }
            case BIZRNO -> {
                String text = textOf(value);
                boolean formatOk = pattern.matcher(text).matches();
                // Check digit only when the rule criterion is true, same as JUMIN. | 검증번호 검사는 JUMIN 과 같이 규칙 기준값이 true 일 때만
                yield formatOk && (!isChecksumEnabled(checkValue) || isBizrnoChecksumValid(text));
            }
            case DATE -> {
                // 타입에 따라 다르게 처리: 문자열 파싱 or Temporal 객체 valid 체크
                // No year lower bound: a fixed "current year - 100" limit rejected valid dates such as birth dates of people over 100. | 연도 하한 없음: "현재 연도 - 100" 고정 하한은 100세 이상 생년월일 같은 정상 날짜를 거부했음
                if (value instanceof Temporal temporal) {
                    // Temporal 객체 (LocalDate, LocalDateTime 등): 날짜(연도)를 가진 타입이면 유효 (LocalTime 등은 무효)
                    // Instant 는 연도 필드가 없지만 날짜가 정해지는 시각이므로 유효(DATE_AFTER·DATE_BEFORE 와 같음)
                    yield temporal instanceof Instant || temporal.isSupported(java.time.temporal.ChronoField.YEAR);
                }
                if (value instanceof java.util.Date || value instanceof Calendar) {
                    // java.util.Date / java.sql.Date / Calendar: 이미 유효한 날짜 객체
                    yield true;
                }

                if (value instanceof String || value instanceof Number) {
                    // 숫자(20250101)는 브라우저가 보는 글자로 판정한다. DATE_AFTER·DATE_BEFORE 가 읽는 글자만 받는다 — 더 받으면 DATE 는
                    // 통과하는데 비교는 조용히 빠진다. 시각은 datetime-local 이 보내는 모양(2026-01-02T10:30)만 받는다
                    yield textOf(value).indexOf(' ') < 0 && toComparableDateTime(value) != null;
                }

                yield false;
            }
            case DATE_AFTER, DATE_BEFORE -> {
                Object targetValue = resolveTargetValue(target, checkValue, outerTargets);
                if (S2Util.isEmpty(targetValue))
                    yield true; // 타겟 empty 시 무시 (optional 의미)

                // 타입이 달라도 비교되도록 양쪽을 LocalDateTime 으로 바꿈. 날짜로 볼 수 없으면 형식 검사(DATE)에 맡기고 통과
                Moment moment = momentOf(value);
                Moment targetMoment = momentOf(targetValue);
                if (moment == null || targetMoment == null || moment.timeOnly() != targetMoment.timeOnly()) {
                    boolean misdeclared = moment == null ? !isText(value) || !isFormatChecked()
                            : targetMoment != null || !isText(targetValue);
                    if (misdeclared) {
                        S2PropertyCheck.warnNotCompared(this, target, value, targetValue);
                    }
                    yield true;
                }
                int order = moment.at().compareTo(targetMoment.at());
                yield ruleType == S2RuleType.DATE_AFTER ? order >= 0 : order <= 0;
            }
            case EQUALS_FIELD -> {
                Object targetValue = resolveTargetValue(target, checkValue, outerTargets);
                // 여러 값(다중 선택·체크박스 그룹)은 순서와 관계없이 같은 값들인지 본다(브라우저와 같음 — 이전에는 순서까지 비교)
                List<Object> values = multiValues(value);
                List<Object> targets = multiValues(targetValue);
                if (values != null && targets != null) {
                    yield sortedTexts(values).equals(sortedTexts(targets));
                }
                if (value instanceof Number && targetValue instanceof Number) {
                    // 타입이 달라도(Integer 와 Long) 크기가 같으면 같은 값
                    BigDecimal number = toDecimal(value);
                    BigDecimal targetNumber = toDecimal(targetValue);
                    if (number != null && targetNumber != null) {
                        yield number.compareTo(targetNumber) == 0;
                    }
                }
                yield Objects.equals(value, targetValue);
            }
            case JUMIN -> isJuminValid(String.valueOf(value), isChecksumEnabled(checkValue));
            case NESTED, EACH -> true;
            default -> false;
        };
    }

    /**
     * Checks if the value is invalid according to this rule.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 검증 대상 값이 이 규칙에 유효하지 않은지 확인합니다 ({@code !isValid()}).
     *
     * @param value  The value to validate | 검증할 인자 값
     * @param target The root target object | 루트 대상 객체
     * @return {@code true} if invalid | 유효하지 않은 경우 true
     */
    public boolean isInvalid(Object value, Object target) {
        return isInvalid(value, target, null);
    }

    /**
     * Checks if the value is invalid according to this rule with root context support.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 루트 컨텍스트를 지원하여 검증 대상 값이 이 규칙에 유효하지 않은지 확인합니다 ({@code !isValid()}).
     *
     * @param value      The value to validate | 검증할 인자 값
     * @param target     The current target object | 현재 대상 객체
     * @param rootTarget The top-level root target object | 최상위 루트 대상 객체
     * @return {@code true} if invalid | 유효하지 않은 경우 true
     */
    public boolean isInvalid(Object value, Object target, Object rootTarget) {
        return !isValid(value, target, rootTarget);
    }

    /**
     * Resolves the target value for cross-field comparison rules.
     * <p>
     * For a field of a numbered row ({@code items[0].end}), searches that row first, then each row around it.
     * Searches the local {@code target} next (e.g. row item in a collection).
     * If {@code checkValue} contains a wildcard marker (e.g. {@code "items[].start"}),
     * it extracts the relative field name ({@code "start"}) and resolves it against {@code target}.
     * If not found on {@code target}, searches {@code outerTargets} in order (nearest parent first, root last) to allow
     * referencing outer or global fields. A short name ({@code "start"}) that turns out to be the field itself is skipped, so
     * the {@code start} of a row can be compared with the outer {@code start}.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 교차 필드 검증 규칙을 위한 기준 필드 값을 해석합니다.
     * <p>
     * 번호를 적은 행의 필드({@code items[0].end})면 그 행부터, 이어서 그 행을 감싼 행에서 조회합니다.
     * 그다음 로컬 {@code target}(예: 컬렉션 내의 특정 행 아이템)에서 값을 조회합니다.
     * 만약 {@code checkValue}에 와일드카드 표기(예: {@code "items[].start"})가 포함되어 있다면,
     * 상대 경로({@code "start"})를 추출하여 {@code target}에서 재조회합니다.
     * {@code target}에서 찾지 못한 경우 {@code outerTargets}를 순서대로(가까운 부모 먼저, 루트 마지막) 조회하여 상위/전역 필드 참조를 지원합니다.
     * 짧게 적은 이름({@code "start"})이 검증 중인 필드 자신이면 건너뛰므로, 행의 {@code start} 를 바깥의 {@code start} 와 비교할 수 있습니다.
     * </p>
     *
     * @param target     The current target object | 현재 대상 객체
     * @param checkValue The criterion field name or expression | 기준 필드명 또는 표현식
     * @param outerTargets Outer objects, nearest first | 가까운 순서의 바깥 객체들
     * @return The resolved target value, or {@code null} | 해석된 기준 값 (없으면 null)
     */
    private Object resolveTargetValue(Object target, Object checkValue, List<Object> outerTargets) {
        return trimIfString(unwrapOptional(lookupTargetValue(target, checkValue, outerTargets)));
    }

    private Object lookupTargetValue(Object target, Object checkValue, List<Object> outerTargets) {
        if (checkValue == null) {
            return null;
        }

        // "items[].start" 는 그 행의 start 를 가리킨다
        String name = String.valueOf(checkValue);
        int wildcard = name.indexOf("[].");
        String inRow = wildcard >= 0 ? name.substring(wildcard + 3) : name;

        // 빈 값(공백 문자열·빈 컬렉션)이면 없는 것으로 보고 다음 후보를 찾는다(getValue 는 빈 값을 그대로 돌려줌)
        // 0. 번호를 적은 이름(items[0].end)이면 와일드카드 행(items[].end)과 같이 가까운 행부터 조회
        List<String> rows = field != null ? field.numberedRows : List.of();
        List<String> outerRows = field != null && !outerTargets.isEmpty() ? field.outerRows : List.of();
        // 짧게 적은 이름이 자기 자신이면 건너뛴다. 번호까지 적은 경로(items[0].start)는 첫 행과 비교하려고 자신을 가리킬 수 있다
        String self = field != null && !name.contains("[") ? field.nameInOwner : null;
        if (wildcard < 0) {
            for (String row : rows) {
                String candidate = row + "." + name;
                Object value = candidate.equals(self) ? null : S2Util.getValue(target, candidate);
                if (!S2Util.isEmpty(value)) {
                    return value;
                }
            }
        } else if (field != null && !name.substring(0, wildcard + 3).equals(field.rowPrefix())) {
            // "items[].start" 는 그 컬렉션의 행에서만 조회(읽고 있는 행 자신이면 2번에서 찾는다)
            String collection = name.substring(0, wildcard);
            for (String row : outerRows) {
                if (row.substring(0, row.lastIndexOf('[')).equals(collection)) {
                    return S2Util.getValue(outerTargets.get(0), row + "." + inRow);
                }
            }
            for (String row : rows) {
                if (row.substring(0, row.lastIndexOf('[')).equals(collection)) {
                    return S2Util.getValue(target, row + "." + inRow);
                }
            }
        }

        // 1. 직접 target에서 조회 (상대 필드명: "start" 또는 단일 객체 프로퍼티)
        Object value = name.equals(self) && !outerTargets.isEmpty() ? null : S2Util.getValue(target, checkValue);
        if (!S2Util.isEmpty(value)) {
            return value;
        }

        // 2. checkValue가 와일드카드 표기("items[].start")를 포함하는 경우, 상대 경로("start") 추출 후 target에서 재조회
        if (checkValue instanceof String checkStr && checkStr.contains("[]")) {
            int bracketIndex = checkStr.indexOf("[]");
            String relative = checkStr.substring(bracketIndex + 2);
            if (relative.startsWith(".")) {
                relative = relative.substring(1);
            }
            if (!relative.isEmpty()) {
                value = S2Util.getValue(target, relative);
                if (!S2Util.isEmpty(value)) {
                    return value;
                }
            }
        }

        // 3. target에서 찾지 못하면 바깥 객체들(가까운 순서: 부모 객체 → ... → 루트)에서 조회
        // 와일드카드 앞에 번호로 적은 행(items[0].subs[].end 의 items[0])은 그보다 가깝다
        for (String row : outerRows) {
            value = S2Util.getValue(outerTargets.get(0), row + "." + name);
            if (!S2Util.isEmpty(value)) {
                return value;
            }
        }
        for (Object outer : outerTargets) {
            if (outer == null) {
                continue;
            }
            value = S2Util.getValue(outer, checkValue);
            if (!S2Util.isEmpty(value)) {
                return value;
            }
        }

        List<Object> holders = new ArrayList<>(outerTargets);
        rows.forEach(row -> holders.add(S2Util.getValue(target, row)));
        outerRows.forEach(row -> holders.add(S2Util.getValue(outerTargets.get(0), row)));
        S2PropertyCheck.warnIfNowhere(inRow, target, null, holders);
        return null;
    }

    /**
     * 공백만인 문자열(빈 값으로 보는 값)에 대한 상한 규칙 판정: 원래 길이·바이트가 기준을 넘으면 실패.
     * LENGTH 는 정확한 길이지만 빈 값이므로 기준을 넘을 때만 실패한다. 그 밖의 규칙·빈 문자열은 통과.
     */
    private boolean withinUpperLimitWhenBlank(Object rawValue) {
        if (!(rawValue instanceof String raw) || raw.isEmpty()) {
            return true;
        }
        return switch (ruleType) {
            case LENGTH, MAX_LENGTH -> raw.length() <= toIntCriterion(checkValue);
            case MAX_BYTE -> raw.getBytes(StandardCharsets.UTF_8).length <= toIntCriterion(checkValue);
            default -> true;
        };
    }

    /** Rules judged per element for multiple values (collections, arrays) | 여러 값(컬렉션·배열)이면 요소마다 판정하는 규칙 */
    private static final java.util.Set<S2RuleType> ELEMENT_WISE = java.util.EnumSet.of(S2RuleType.LENGTH,
            S2RuleType.MIN_LENGTH, S2RuleType.MAX_LENGTH, S2RuleType.MIN_BYTE, S2RuleType.MAX_BYTE, S2RuleType.MIN_VALUE,
            S2RuleType.MAX_VALUE, S2RuleType.DATE, S2RuleType.REGEX, S2RuleType.NUMBER, S2RuleType.TEXT_INTACT,
            S2RuleType.TEXT_COMBINE, S2RuleType.MPHONE_NO, S2RuleType.TEL_NO, S2RuleType.INTERNATIONAL_TEL_NO,
            S2RuleType.EMAIL, S2RuleType.ZIP, S2RuleType.LOGIN_ID, S2RuleType.PASSWORD, S2RuleType.PASSWORD_ANSWR,
            S2RuleType.BIZRNO, S2RuleType.NWINO, S2RuleType.JUMIN);

    /** 다중 값 비교용: 각 요소를 앞뒤 공백을 뺀 문자열로 바꿔 정렬(브라우저 EQUALS_FIELD 의 sort() 비교와 같음) */
    private static List<String> sortedTexts(List<Object> values) {
        return values.stream().map(v -> v == null ? "" : S2Whitespace.trim(String.valueOf(v))).sorted().toList();
    }

    /** 값이 있는지, 몇 개인지만 보는 규칙인지 */
    boolean judgesPresenceOrSize() {
        return ruleType == S2RuleType.REQUIRED || ruleType == S2RuleType.MIN_SIZE || ruleType == S2RuleType.MAX_SIZE;
    }

    /**
     * Returns the number of values: the size of a collection, array or map, or one for a single value.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 값의 개수를 반환합니다. 컬렉션·배열·Map 은 크기, 단일 값은 1 입니다.
     *
     * @param value The value | 값
     * @return The number of values | 값의 개수
     */
    private static int sizeOf(Object value) {
        if (value instanceof Map<?, ?> map) {
            return map.size();
        }
        List<Object> elements = multiValues(value);
        return elements != null ? elements.size() : 1;
    }

    /**
     * Returns the elements of a collection or array, or null for a single value.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 컬렉션·배열이면 요소 목록을, 단일 값이면 null 을 반환합니다.
     *
     * @param value The value | 값
     * @return The elements, or null | 요소 목록 (단일 값이면 null)
     */
    static List<Object> multiValues(Object value) {
        if (value instanceof Collection<?> collection) {
            return new java.util.ArrayList<>(collection);
        }
        if (value != null && value.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(value);
            List<Object> list = new java.util.ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                list.add(java.lang.reflect.Array.get(value, i));
            }
            return list;
        }
        return null;
    }

    /**
     * Date or date-time text: yyyyMMdd with optional '-'/'.' separators and an optional dot after the day (2026.01.02.), then
     * optional (T| )HH:mm[:ss[.fraction]] | 날짜·일시 문자열 형식. 일 뒤의 점(2026.01.02.)도 받는다
     */
    private static final Pattern DATE_TIME_TEXT = Pattern
            .compile("(\\d{4})[-.]?(\\d{2})[-.]?(\\d{2})\\.?(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.\\d{1,9})?)?)?");

    /**
     * Converts a date value into a {@link LocalDateTime} for DATE_AFTER/DATE_BEFORE comparison, so values of different
     * types compare correctly. A date without time is the start of the day; zoned values and {@code java.util.Date}
     * are converted to the system time zone. Text accepts {@code yyyyMMdd} (with optional {@code -}/{@code .}
     * separators, and a dot after the day) and an optional time ({@code T} or space, {@code HH:mm[:ss[.fraction]]}, the fraction is ignored),
     * the same as the client.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * DATE_AFTER/DATE_BEFORE 비교를 위해 날짜 값을 {@link LocalDateTime}으로 바꿉니다. 타입이 서로 달라도 올바르게 비교됩니다. 시간이 없는
     * 날짜는 그날 0시, 시간대가 있는 값과 {@code java.util.Date}는 시스템 시간대로 바꿉니다. 문자열은 {@code yyyyMMdd}({@code -}/{@code .}
     * 구분자와 일 뒤의 점은 선택)와 선택적 시간({@code T} 또는 공백 뒤 {@code HH:mm[:ss[.소수]]}, 소수 무시)을 받으며 클라이언트와 같습니다.
     *
     * @param value The value to convert | 변환할 값
     * @return The date-time, or null if the value is not a recognizable date | 일시 (날짜로 볼 수 없으면 null)
     */
    static LocalDateTime toComparableDateTime(Object value) {
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (value instanceof LocalDate ld) {
            return ld.atStartOfDay();
        }
        if (value instanceof ZonedDateTime zdt) {
            return zdt.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        }
        if (value instanceof OffsetDateTime odt) {
            return odt.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        }
        if (value instanceof Instant instant) {
            return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
        }
        if (value instanceof java.sql.Date sqlDate) {
            // java.sql.Date.toInstant()는 UnsupportedOperationException 을 던지므로 toLocalDate() 사용
            return sqlDate.toLocalDate().atStartOfDay();
        }
        if (value instanceof java.sql.Time) {
            return null; // 날짜가 없는 시각(LocalTime 과 같음). toInstant() 는 예외를 던진다
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        }
        if (value instanceof Calendar calendar) {
            return LocalDateTime.ofInstant(calendar.toInstant(), ZoneId.systemDefault());
        }
        if (isText(value)) {
            Matcher m = DATE_TIME_TEXT.matcher(S2Whitespace.trim(textOf(value)));
            if (!m.matches()) {
                return null;
            }
            try {
                return LocalDateTime.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                        Integer.parseInt(m.group(3)),
                        m.group(4) != null ? Integer.parseInt(m.group(4)) : 0,
                        m.group(5) != null ? Integer.parseInt(m.group(5)) : 0,
                        m.group(6) != null ? Integer.parseInt(m.group(6)) : 0);
            } catch (DateTimeException e) {
                return null;
            }
        }
        return null;
    }

    /** 브라우저에서 글자로 보이는 값인지(숫자 타입으로 받은 20250101 도 글자로 읽는다) */
    private static boolean isText(Object value) {
        return value instanceof String || value instanceof Number;
    }

    /** DATE_AFTER·DATE_BEFORE 가 비교하는 때. 날짜가 없는 시각({@code timeOnly})은 시각끼리만 비교한다 */
    private record Moment(LocalDateTime at, boolean timeOnly) {}

    /** 날짜가 없는 시각에 붙이는 날 */
    private static final LocalDate ANY_DAY = LocalDate.of(2000, 1, 1);

    /** 년월(2026-01)·연도(2026) 글자. 구분자 없는 여섯 자리는 yyMMdd 와 구별할 수 없어 읽지 않는다 */
    private static final Pattern MONTH_OR_YEAR_TEXT = Pattern.compile("\\d{4}([-.]\\d{2})?");

    /** 시간대가 붙은 일시 글자(2026-01-02T00:00:00Z). 앞부분의 형식은 {@link #toComparableDateTime} 이 본다 */
    private static final Pattern ZONED_TEXT = Pattern.compile("([-.\\d]+[T ][\\d:.]+)(Z|[+-]\\d{2}:?\\d{2})");

    /**
     * Reads a value for DATE_AFTER/DATE_BEFORE, or returns null. On top of what {@link #toComparableDateTime} reads: a
     * time of day, a month (its first day), a year (January 1) and date-time text with a time zone. They are kept apart
     * because the DATE rule must not accept them as text. Same as the client ({@code momentOf}).
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * DATE_AFTER/DATE_BEFORE 가 비교할 값을 읽습니다(읽을 수 없으면 null). {@link #toComparableDateTime} 이 읽는 것에 더해 시각,
     * 년월(그 달 1일), 연도(그해 1월 1일), 시간대가 붙은 일시 글자를 읽습니다. DATE 규칙이 이런 글자를 받으면 안 되므로 따로 둡니다.
     * 클라이언트({@code momentOf})와 같습니다.
     */
    private static Moment momentOf(Object value) {
        if (value instanceof LocalTime time) {
            return new Moment(time.atDate(ANY_DAY), true);
        }
        if (value instanceof java.sql.Time time) {
            return new Moment(time.toLocalTime().atDate(ANY_DAY), true);
        }
        LocalDateTime dateTime;
        if (value instanceof YearMonth month) {
            dateTime = month.atDay(1).atStartOfDay();
        } else if (value instanceof Year year) {
            dateTime = year.atDay(1).atStartOfDay();
        } else {
            dateTime = toComparableDateTime(value);
        }
        if (dateTime != null || !isText(value)) {
            return dateTime != null ? new Moment(dateTime, false) : null;
        }

        String text = S2Whitespace.trim(textOf(value));
        if (MONTH_OR_YEAR_TEXT.matcher(text).matches()) {
            dateTime = toComparableDateTime(text + (text.length() == 4 ? "-01-01" : "-01"));
            return dateTime != null ? new Moment(dateTime, false) : null;
        }
        Matcher zoned = ZONED_TEXT.matcher(text);
        if (zoned.matches()) {
            dateTime = toComparableDateTime(zoned.group(1));
            try {
                return dateTime == null ? null
                        : new Moment(toComparableDateTime(dateTime.atOffset(ZoneOffset.of(zoned.group(2)))), false);
            } catch (DateTimeException e) {
                return null; // 없는 시간대(+19:00)
            }
        }
        dateTime = toComparableDateTime(ANY_DAY + "T" + text);
        return dateTime != null ? new Moment(dateTime, true) : null;
    }

    /** 같은 필드의 DATE 규칙이 잘못 적힌 글자를 오류로 알리는지 */
    private boolean isFormatChecked() {
        return field != null && field.getRules().stream().anyMatch(rule -> rule.getRuleType() == S2RuleType.DATE);
    }

    /**
     * Resolves the appropriate error message template based on locale and precedence.
     * <p>
     * Follows the 4-step resolution hierarchy described in the class-level documentation.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 로케일과 우선순위를 고려하여 최종 에러 메시지 템플릿을 결정합니다.
     * <p>
     * 클래스 레벨 문서에 기술된 4단계 결정 시스템을 기반으로 최적의 메시지를 탐색합니다.
     * </p>
     *
     * @param locale The user's current locale | 사용자의 현재 로케일
     * @return The resolved message template | 결정된 메시지 템플릿
     */
    public String getErrorMessageTemplate(Locale locale) {
        // 공개 메서드라 null 로 불러도 NPE 대신 기본 로케일
        return messageTemplate(locale != null ? locale : S2Validator.getDefaultLocale());
    }

    private String messageTemplate(Locale locale) {
        boolean explicitKey = !errorMessageKey.equals(ruleType.getErrorMessageKey());
        if (explicitKey) {
            java.util.Optional<String> found = S2Validator.findMessage(errorMessageKey, locale);
            if (found.isPresent()) {
                return found.get();
            }
        }
        String template = findTemplate(messageTemplates, locale);
        if (template != null) {
            return template;
        }
        // 규칙에 단 메시지가 없을 때만 내장 키(valid.err.*)를 번들에서 찾고, 없으면 S2RuleType 의 기본값
        return S2Validator.findMessage(ruleType.getErrorMessageKey(), locale)
                .orElseGet(() -> ruleType.getErrorMessageTemplate(locale));
    }

    /** 메시지 템플릿을 넣을 키: 언어 태그({@code ko}, {@code zh-TW}). 로케일이 없거나 언어가 없으면 모든 언어 */
    static String templateKey(Locale locale) {
        return locale == null || locale.getLanguage().isEmpty() ? ANY_LANGUAGE : locale.toLanguageTag();
    }

    /** 규칙에 단 템플릿: 요청 로케일 → 모든 언어 → 기본 로케일. 없으면 null */
    static String findTemplate(Map<String, String> templates, Locale locale) {
        if (templates.isEmpty()) {
            return null;
        }
        String template = findLanguageTemplate(templates, locale);
        if (template == null) {
            template = nullIfBlank(templates.get(ANY_LANGUAGE));
        }
        return template != null ? template : findLanguageTemplate(templates, S2Validator.getDefaultLocale());
    }

    /** 그 언어의 템플릿: 국가까지 같은 것(zh-TW) → 언어(zh) → 같은 언어의 다른 국가에 단 것 중 먼저 단 것 */
    private static String findLanguageTemplate(Map<String, String> templates, Locale locale) {
        String language = locale.getLanguage();
        if (language.isEmpty()) {
            return null;
        }
        for (String key : List.of(locale.toLanguageTag(), language + "-" + locale.getCountry(), language)) {
            String template = nullIfBlank(templates.get(key));
            if (template != null) {
                return template;
            }
        }
        return templates.entrySet().stream().filter(e -> e.getKey().startsWith(language + "-") && !e.getValue().isBlank())
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    private static String nullIfBlank(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    /**
     * 이미 완성된 문구에 든 기준값 글자(정규식 {@code [A-Z]{1}})를 {@code {1}} 자리로 되돌린다. 문구는 템플릿으로 다시 읽히므로 그대로
     * 두면 기준값 안의 {@code {1}} 이 한 번 더 바뀐다.
     */
    static String withCriterionPlaceholder(String message, Object criterion) {
        String text = String.valueOf(criterion);
        return text.contains("{0}") || text.contains("{1}") ? message.replace(text, "{1}") : message;
    }

    /**
     * Checks if this rule matches the given type.
     *
     * @param type The type to compare | 비교할 타입
     * @return {@code true} if matched | 일치하는 경우 true
     */
    public boolean isType(S2RuleType type) {
        return this.ruleType == type;
    }

    /**
     * Returns the validation rule type.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 설정된 검증 규칙 타입을 반환합니다.
     *
     * @return The rule type | 검증 규칙 타입
     */
    public S2RuleType getRuleType() {
        return ruleType;
    }

    /**
     * Returns the criterion value (checkValue).
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 검증의 기준이 되는 값(checkValue)을 반환합니다.
     *
     * @return The value being used for verification | 검증 기준값
     */
    public Object getCheckValue() {
        return checkValue;
    }

    /**
     * Returns the localized error message property key.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 설정된 에러 메시지 프로퍼티 키를 반환합니다.
     *
     * @return The property key | 에러 메시지 프로퍼티 키
     */
    public String getErrorMessageKey() {
        return errorMessageKey;
    }

    /** 글자 규칙이 볼 값. 실수는 사용자가 입력한 모양으로 본다 — 5.0 은 "5", 1.2345678E7 은 "12345678" */
    private static String textOf(Object value) {
        if (value instanceof Double || value instanceof Float) {
            BigDecimal decimal = toDecimal(value);
            if (decimal != null) {
                return decimal.stripTrailingZeros().toPlainString();
            }
        }
        return String.valueOf(value);
    }

    /**
     * Determines whether the given value represents a boolean {@code true}.
     * <p>
     * Supports {@link Boolean#TRUE}, case-insensitive strings {@code "true"} and {@code "on"}
     * (commonly sent by HTML checkboxes), and single-element arrays or collections containing such values.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주어진 값이 boolean {@code true}를 나타내는지 확인합니다.
     * {@link Boolean#TRUE}, 대소문자 구분 없는 문자열 {@code "true"} 및 {@code "on"} (HTML 체크박스 전송 값),
     * 그리고 해당 값을 포함하는 단일 요소 배열이나 컬렉션을 지원합니다.
     *
     * @param value The value to check | 검사할 값
     * @return {@code true} if the value represents true | true를 나타내면 true
     */
    private static boolean isTrue(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof String str) {
            String trimmed = S2Whitespace.trim(str);
            // Spring 이 불리언으로 바꿔 주는 글자와 같게(체크박스 value="1"·"yes")
            return "true".equalsIgnoreCase(trimmed) || "on".equalsIgnoreCase(trimmed) || "yes".equalsIgnoreCase(trimmed)
                    || "1".equals(trimmed);
        }
        if (value instanceof Object[] arr) {
            return arr.length == 1 && isTrue(arr[0]);
        }
        if (value instanceof Collection<?> col) {
            return col.size() == 1 && isTrue(col.iterator().next());
        }
        if (value instanceof boolean[] arr) {
            return arr.length == 1 && arr[0];
        }
        return false;
    }

    /**
     * Determines whether the given value represents a boolean {@code false}.
     * <p>
     * Supports {@code null}, empty string, {@link Boolean#FALSE}, case-insensitive strings
     * {@code "false"} and {@code "off"}, and empty or single-element arrays/collections containing such values.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주어진 값이 boolean {@code false}를 나타내는지 확인합니다.
     * {@code null}, 빈 문자열, {@link Boolean#FALSE}, 대소문자 구분 없는 문자열 {@code "false"} 및 {@code "off"},
     * 그리고 비어 있거나 해당 값을 포함하는 단일 요소 배열/컬렉션을 지원합니다.
     *
     * @param value The value to check | 검사할 값
     * @return {@code true} if the value represents false | false를 나타내면 true
     */
    private static boolean isFalse(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof Boolean b) {
            return !b;
        }
        if (value instanceof String str) {
            String trimmed = S2Whitespace.trim(str);
            return trimmed.isEmpty() || "false".equalsIgnoreCase(trimmed) || "off".equalsIgnoreCase(trimmed)
                    || "no".equalsIgnoreCase(trimmed) || "0".equals(trimmed);
        }
        if (value instanceof Object[] arr) {
            return arr.length == 0 || (arr.length == 1 && isFalse(arr[0]));
        }
        if (value instanceof Collection<?> col) {
            return col.isEmpty() || (col.size() == 1 && isFalse(col.iterator().next()));
        }
        if (value instanceof boolean[] arr) {
            return arr.length == 0 || (arr.length == 1 && !arr[0]);
        }
        return false;
    }

    /**
     * Converts a value or criterion to {@link Double}, supporting both {@link Number} and numeric {@link String}.
     *
     * @param obj Value to convert | 변환할 값
     * @return Double value, or {@code null} if unparseable | Double 값 또는 변환 실패 시 null
     */
    static Double toDouble(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof Number n) {
            return n.doubleValue();
        }
        String str = S2Whitespace.trim(obj.toString());
        // Accept only plain decimal notation so the result matches the client (rejects "1,000", "25abc", "25d", "NaN"). | 클라이언트와 판정이 같도록 일반 십진 표기만 허용 ("1,000", "25abc", "25d", "NaN" 거부)
        if (!NUMERIC_PATTERN.matcher(str).matches()) {
            return null;
        }
        try {
            return Double.parseDouble(str);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Converts a value or criterion to an exact {@link BigDecimal}, supporting {@link Number} and numeric
     * {@link String} (plain decimal notation only, same as the client). Used for MIN_VALUE/MAX_VALUE and numeric
     * conditions so that values beyond double precision (more than 15-16 significant digits) compare exactly;
     * {@code s2.validator.js} compares the same way.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 값이나 기준값을 정확한 {@link BigDecimal}로 바꿉니다. {@link Number}와 숫자 {@link String}(클라이언트와 같은 일반 십진
     * 표기만)을 지원합니다. MIN_VALUE/MAX_VALUE 와 숫자 조건에서 double 정밀도(유효숫자 15~16자리)를 넘는 값도 정확히
     * 비교하기 위해 쓰며, {@code s2.validator.js}도 같은 방식으로 비교합니다.
     *
     * @param obj Value to convert | 변환할 값
     * @return Exact decimal, or {@code null} if not a finite plain decimal number | 정확한 십진수, 유한한 일반 십진수가 아니면 null
     */
    static BigDecimal toDecimal(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof BigDecimal decimal) {
            return decimal;
        }
        if (obj instanceof BigInteger integer) {
            return new BigDecimal(integer);
        }
        if (obj instanceof Long || obj instanceof Integer || obj instanceof Short || obj instanceof Byte
                || obj instanceof java.util.concurrent.atomic.AtomicInteger
                || obj instanceof java.util.concurrent.atomic.AtomicLong) {
            return BigDecimal.valueOf(((Number) obj).longValue());
        }
        if (obj instanceof Float f) {
            // double 로 넓히면 0.1f 가 0.10000000149011612 가 된다
            return Float.isFinite(f) ? new BigDecimal(f.toString()) : null;
        }
        if (obj instanceof Number number) {
            double d = number.doubleValue();
            // 가장 짧은 십진 표기(브라우저의 String(number) 와 같은 값)로 변환
            return Double.isFinite(d) ? BigDecimal.valueOf(d) : null;
        }
        String str = S2Whitespace.trim(obj.toString());
        if (str.length() > MAX_NUMBER_TEXT || !NUMERIC_PATTERN.matcher(str).matches()) {
            return null;
        }
        try {
            return new BigDecimal(str);
        } catch (NumberFormatException | ArithmeticException e) {
            return null; // 지수가 너무 큰 경우 등
        }
    }

    /** 기준값을 받지 않는 규칙에 준 기준값을 거부한다. 조용히 버리면 메시지 키나 날짜 형식을 준 줄 알고 지나간다 */
    private static void rejectUnusedCriterion(S2RuleType ruleType, Object checkValue) {
        if (S2Util.isEmpty(checkValue)) {
            return;
        }
        switch (ruleType) {
            case REQUIRED, ASSERT_TRUE, ASSERT_FALSE, DATE, NUMBER, TEXT_INTACT, TEXT_COMBINE, MPHONE_NO, TEL_NO,
                    INTERNATIONAL_TEL_NO, EMAIL, ZIP, LOGIN_ID, PASSWORD, PASSWORD_ANSWR, NWINO -> throw new IllegalArgumentException(
                            "[S2Rule] " + ruleType + " takes no criterion, but was: " + checkValue
                                    + " (to set a message key, pass it as the third argument: rule(" + ruleType + ", null, key))");
            case JUMIN, BIZRNO -> {
                String text = S2Whitespace.trim(String.valueOf(checkValue));
                if (!"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
                    throw new IllegalArgumentException("[S2Rule] " + ruleType
                            + " takes true or false (whether to verify the check digit), but was: " + checkValue);
                }
            }
            default -> {
                // 그 밖의 규칙은 기준값을 쓴다
            }
        }
    }

    /** 세 자리마다 쉼표를 넣은 수(1,000,000) */
    private static final Pattern GROUPED_NUMBER = Pattern.compile("[+-]?\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?");

    /**
     * 조건({@code when("price", GTE, 1000000)})이 볼 수. {@link #toDecimal} 과 달리 "1,000,000" 도 읽는다. 값 규칙에는 쓰지 않는다 —
     * 글자로 받은 "1,000" 이 MIN_VALUE 를 통과하면 그 뒤에 수로 바꾸는 코드가 실패한다.
     */
    static BigDecimal toConditionDecimal(Object value) {
        if (value instanceof CharSequence text) {
            String str = S2Whitespace.trim(text.toString());
            if (str.length() <= MAX_NUMBER_TEXT && GROUPED_NUMBER.matcher(str).matches()) {
                return toDecimal(str.replace(",", ""));
            }
        }
        return toDecimal(value);
    }

    /**
     * Rejects numeric criteria that can never be evaluated consistently, at rule creation time.
     * <p>
     * MIN_VALUE/MAX_VALUE need a finite plain decimal number: NaN/Infinity make every comparison false and are
     * serialized as invalid JSON, which disables client validation for the whole form. Length, byte and size rules need
     * a non-negative integer, otherwise validation fails later with {@link NumberFormatException} or a negative limit
     * rejects every value.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 일관되게 평가할 수 없는 숫자 기준값을 규칙 생성 시점에 거부합니다.
     * <p>
     * MIN_VALUE/MAX_VALUE 는 유한한 일반 십진수가 필요합니다. NaN/Infinity 는 모든 비교를 false 로 만들고 올바르지 않은 JSON 으로
     * 직렬화되어 폼 전체의 클라이언트 검증을 끕니다. 길이·바이트·개수 규칙은 0 이상의 정수가 필요하며, 아니면 검증 시점에
     * {@link NumberFormatException}으로 실패하거나 음수 상한이 모든 값을 거부합니다.
     * </p>
     *
     * @param ruleType   The rule type | 규칙 타입
     * @param checkValue The criterion | 기준값
     * @throws IllegalArgumentException If the criterion is not usable | 기준값을 쓸 수 없는 경우
     */
    private static void validateNumericCriterion(S2RuleType ruleType, Object checkValue) {
        switch (ruleType) {
            case MIN_VALUE, MAX_VALUE -> {
                Double number = toDouble(checkValue);
                if (number == null || number.isNaN() || number.isInfinite()) {
                    throw new IllegalArgumentException(
                            "[S2Rule] " + ruleType + " requires a finite number criterion, but was: " + checkValue);
                }
            }
            case LENGTH, MIN_LENGTH, MAX_LENGTH, MIN_BYTE, MAX_BYTE, MIN_SIZE, MAX_SIZE -> {
                int criterion;
                try {
                    criterion = toIntCriterion(checkValue);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(
                            "[S2Rule] " + ruleType + " requires an integer criterion, but was: " + checkValue, e);
                }
                // 음수 길이·개수는 MAX 규칙이면 모든 값을 거부하고 MIN 규칙이면 아무것도 검사하지 않는 설정 실수
                if (criterion < 0) {
                    throw new IllegalArgumentException(
                            "[S2Rule] " + ruleType + " requires a non-negative integer criterion, but was: " + checkValue);
                }
            }
            default -> {
                // Other rule types have no numeric criterion | 그 밖의 규칙은 숫자 기준값이 없음
            }
        }
    }

    /**
     * Parses an integer criterion (length/byte rules), ignoring surrounding whitespace like the client's {@code parseInt}.
     * <p>
     * Used both at rule creation and at validation so both accept exactly the same criteria.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 정수 기준값(길이·바이트 규칙)을 클라이언트의 {@code parseInt}처럼 앞뒤 공백을 무시하고 파싱합니다.
     * <p>
     * 규칙 생성 시점과 판정 시점에 함께 써서 두 곳이 정확히 같은 기준값을 받아들이게 합니다.
     * </p>
     *
     * @param checkValue The criterion | 기준값
     * @return The integer criterion | 정수 기준값
     * @throws NumberFormatException If the criterion is not an integer | 정수가 아닌 경우
     */
    private static int toIntCriterion(Object checkValue) {
        return Integer.parseInt(String.valueOf(checkValue).trim());
    }

    /** 형식 규칙의 정규식을 미리 만든다. 문법이 틀린 REGEX 는 모든 값을 거부하게 되는 설정 실수이므로 바로 알린다. */
    private static Pattern compilePattern(S2RuleType ruleType, Object checkValue) {
        String regex = ruleType == S2RuleType.REGEX ? String.valueOf(checkValue) : ruleType.getRegex();
        if (regex == null) {
            return null;
        }
        return S2Cache.getPattern(regex).orElseThrow(() -> new IllegalArgumentException(
                "[S2Rule] REGEX requires a valid regular expression, but was: " + regex));
    }

    /** {@code Optional} 이면 안의 값(비었으면 null). 이메일이 {@code "Optional[a@b.com]"} 글자로 판정되지 않게 한다. */
    static Object unwrapOptional(Object value) {
        Object current = value;
        while (current instanceof java.util.Optional<?> optional) {
            current = optional.orElse(null);
        }
        return current;
    }

    /**
     * Returns the trimmed string if the value is a {@link String}; otherwise returns it unchanged.
     *
     * @param value Value to normalize | 정규화할 값
     * @return Trimmed string or the original value | 공백 제거된 문자열 또는 원래 값
     */
    private static Object trimIfString(Object value) {
        return value instanceof String str ? S2Whitespace.trim(str) : value;
    }

    /**
     * Returns whether the check digit is requested for JUMIN/BIZRNO ({@code Boolean.TRUE} or {@code "true"}).
     *
     * @param checkValue The rule criterion | 규칙 기준값
     * @return {@code true} if checksum verification is enabled | 검증번호 검사 사용 여부
     */
    private static boolean isChecksumEnabled(Object checkValue) {
        return Boolean.TRUE.equals(checkValue) || "true".equalsIgnoreCase(S2Whitespace.trim(String.valueOf(checkValue)));
    }

    /**
     * Validates a resident registration number: 13 digits (hyphens are ignored), a birth date that exists and is not in the
     * future, and the check digit when it is requested. Same steps as {@code validateJumin} in {@code s2.validator.js}.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주민등록번호를 확인합니다: 숫자 13자리(하이픈은 무시), 달력에 있고 아직 오지 않은 날이 아닌 생년월일, 그리고 요청했으면 검증번호.
     * {@code s2.validator.js} 의 {@code validateJumin} 과 같은 순서입니다.
     *
     * @param text            The number | 번호
     * @param checksumEnabled Whether to verify the check digit | 검증번호 검사 여부
     * @return {@code true} if valid | 유효하면 true
     */
    private static boolean isJuminValid(String text, boolean checksumEnabled) {
        String jumin = S2StringUtil.removeChars(text, '-');

        if (!JUMIN_DIGITS.matcher(jumin).matches()) {
            return false;
        }

        int yy = Integer.parseInt(jumin.substring(0, 2));
        int mm = Integer.parseInt(jumin.substring(2, 4));
        int dd = Integer.parseInt(jumin.substring(4, 6));
        int flag = Character.getNumericValue(jumin.charAt(6));

        int year;
        switch (flag) {
            case 9, 0 -> year = 1800 + yy;
            case 1, 2, 5, 6 -> year = 1900 + yy;
            case 3, 4, 7, 8 -> year = 2000 + yy;
            default -> { return false; }
        }

        // 생년월일 달력 유효성 검증 (윤년 포함). 아직 오지 않은 날은 뒷자리 첫 숫자를 잘못 적은 것이다(80년생이 3 → 2080년생)
        try {
            if (LocalDate.of(year, mm, dd).isAfter(LocalDate.now(KOREA))) {
                return false;
            }
        } catch (DateTimeException e) {
            return false;
        }

        // Checksum is opt-in (checkValue true): numbers issued or changed from Oct 2020 carry random digits regardless of birth date. | 검증번호 검사는 선택(checkValue true): 2020-10 이후 부여·변경된 번호는 출생일과 무관하게 임의번호이므로
        if (!checksumEnabled) {
            return true;
        }

        // 2020년 10월 이후 출생자: 행정안전부 개정(뒷자리 6자리 임의번호 부여)으로 체크섬 생략
        if (year > 2020 || (year == 2020 && mm >= 10)) {
            return true;
        }

        // 2020년 10월 이전 출생자: 기존 Modulo 11 체크섬 알고리즘 적용
        var isKorean = flag < 5 || flag > 8;
        var check = 0;

        for (var i = 0; i < 12; i++) {
            if (isKorean) {
                check += ((i % 8 + 2) * Character.getNumericValue(jumin.charAt(i)));
            } else {
                check += ((9 - i % 8) * Character.getNumericValue(jumin.charAt(i)));
            }
        }

        if (isKorean) {
            check = 11 - (check % 11);
            check %= 10;
        } else {
            var remainder = check % 11;
            if (remainder == 0) {
                check = 1;
            } else if (remainder == 10) {
                check = 0;
            } else {
                check = remainder;
            }

            var check2 = check + 2;
            check = (check2 > 9) ? (check2 - 10) : check2;
        }

        return check == Character.getNumericValue(jumin.charAt(12));
    }

    /** Check digit weights of the business registration number | 사업자등록번호 검증번호 가중치 */
    private static final int[] BIZRNO_WEIGHTS = { 1, 3, 7, 1, 3, 7, 1, 3, 5 };

    /**
     * Verifies the business registration number check digit (10th digit): weighted sum of the first nine digits with
     * weights 1,3,7,1,3,7,1,3,5, plus {@code (9th digit × 5) / 10}; the check digit is {@code (10 - sum % 10) % 10}.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 사업자등록번호 검증번호(10번째 자리)를 확인합니다. 앞 9자리에 가중치 1,3,7,1,3,7,1,3,5 를 곱해 더하고
     * {@code (9번째 자리 × 5) / 10}을 더한 합으로 {@code (10 - 합 % 10) % 10}을 계산합니다.
     *
     * @param text A number that already matched the BIZRNO format | BIZRNO 형식을 통과한 번호
     * @return {@code true} if the check digit matches | 검증번호 일치 여부
     */
    private static boolean isBizrnoChecksumValid(String text) {
        String digits = S2StringUtil.removeChars(text, '-');
        int sum = 0;
        for (int i = 0; i < BIZRNO_WEIGHTS.length; i++) {
            sum += (digits.charAt(i) - '0') * BIZRNO_WEIGHTS[i];
        }
        sum += (digits.charAt(8) - '0') * 5 / 10;
        return (10 - sum % 10) % 10 == digits.charAt(9) - '0';
    }

}
