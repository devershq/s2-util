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

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * High-performance string manipulation utility for the S2Util library.
 * <p>
 * This class provides advanced string processing capabilities, prioritizing
 * memory efficiency and execution speed. It includes specialized logic for
 * Korean language processing (e.g., automatic postposition completion such as {0|이}, {0|을}, {0|은}, {0|로})
 * and case conversions.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * S2Util 라이브러리의 고성능 문자열 처리 유틸리티 클래스입니다.
 * <p>
 * 단순한 문자열 조작을 넘어, 메모리 효율성과 실행 속도를 최우선으로 설계되었습니다.
 * 한국어 특유의 조사 자동 완성('이', '을', '은', '로' 등 조사 중 하나만 넣어도 앞 단어에 맞추어 이/가, 을/를 등 자동 선택)
 * 로직과 다양한 케이스 변환(Camel, Snake 등) 기능을 제공합니다.
 * </p>
 *
 * <h3>Optimization Strategies (최적화 전략)</h3>
 * <ul>
 * <li><b>O(N) Traversal:</b> Many methods avoid heavy regex engines for simple character replacements,
 * performing single-pass O(N) traversals with {@link StringBuilder}.</li>
 * <li><b>Regex Caching:</b> Integration with {@link S2Cache} ensures that pattern compilation
 * overhead is minimized.</li>
 * <li><b>Lookup Tables:</b> Uses boolean arrays (Lookup Tables) for character set matching to
 * achieve O(1) lookup performance during replacement tasks.</li>
 * </ul>
 *
 * @author devers2
 * @version 1.5
 * @since 1.0
 */
public class S2StringUtil {

    private S2StringUtil() {
        // Prevent instantiation
    }

    /**
     * Replaces each substring of the source string that matches the given regular expression.
     * <p>
     * <b>Performance Tip:</b> This method is significantly faster than {@link String#replaceAll(String, String)}
     * because it uses pre-compiled patterns from {@link S2Cache}.
     * </p>
     * <p>
     * As with {@link String#replaceAll(String, String)}, {@code $n} and {@code \} in the replacement are group
     * references and escapes ({@code "$5"} without group 5 throws {@link IndexOutOfBoundsException}); wrap literal text
     * with {@link java.util.regex.Matcher#quoteReplacement(String)}. An invalid regex returns the source unchanged and
     * logs a warning.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주어진 정규표현식과 일치하는 모든 부분을 새로운 문자열로 치환합니다.
     * <p>
     * 표준 {@code String.replaceAll()} 대비 내부적으로 캐싱된 패턴을 활용하므로 반복 호출 시 성능이 우수합니다.
     * </p>
     * <p>
     * {@link String#replaceAll(String, String)}과 같이 치환 문자열의 {@code $n}·{@code \}는 그룹 참조·이스케이프입니다(그룹 5 가
     * 없는데 {@code "$5"}를 넣으면 {@link IndexOutOfBoundsException}). 글자 그대로 넣으려면
     * {@link java.util.regex.Matcher#quoteReplacement(String)}으로 감싸십시오. 잘못된 정규식이면 원본을 그대로 돌려주고 경고 로그를 남깁니다.
     * </p>
     *
     * @param source      The original string
     * @param regex       The regular expression to match
     * @param replacement The string to be substituted for each match
     * @return The resulting string
     */
    public static String replaceAll(String source, String regex, String replacement) {
        // 공백만 있는 원본도 처리한다(공백을 바꾸는 정규식이 있으므로 — 이전에는 isBlank 라 그대로 돌려줌)
        if (source == null || source.isEmpty() || regex == null || regex.isEmpty() || replacement == null) {
            return source;
        }

        return S2Cache.getPattern(regex)
                .map(pattern -> pattern.matcher(source).replaceAll(replacement))
                .orElse(source);
    }

    /**
     * Replaces all occurrences of specified characters with a single replacement string.
     * <p>
     * This implementation bypasses the regex engine and uses a <b>Lookup Table</b> (boolean array)
     * for O(1) character checking, combined with a single-pass {@link StringBuilder} traversal.
     * This makes it substantially faster and more memory-efficient than regex-based alternatives.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 원본 문자열에서 지정된 여러 개의 대상 문자들을 찾아 지정된 문자열로 치환합니다.
     * <p>
     * 정규식 엔진을 거치지 않고 직접 루프를 순회하며, 불린 배열 기반의 룩업 테이블을 사용하여
     * 극도의 속도와 메모리 효율을 보장합니다.
     * </p>
     *
     * <pre>{@code
     * // Remove hyphens and dots
     * S2StringUtil.replaceChars("010-1234.5678", "", '-', '.'); // Result: "01012345678"
     * }</pre>
     *
     * @param source      The original string
     * @param replacement The string to substitute (use "" for removal)
     * @param targets     Characters to be replaced (varargs)
     * @return The modified string, or original if no modifications occurred
     */
    public static String replaceChars(String source, String replacement, char... targets) {
        if (source == null || source.isEmpty() || targets == null || targets.length == 0) {
            return source;
        }

        // 1. 빠른 조회를 위한 Lookup Table 생성 (유니코드 대응)
        // 호출마다 64KB 를 할당하지 않도록 대상 문자 중 가장 큰 값까지만 만든다(대부분 ASCII 라 128 이하).
        char maxTarget = 0;
        for (char t : targets) {
            if (t > maxTarget) {
                maxTarget = t;
            }
        }
        boolean[] targetMap = new boolean[maxTarget + 1];
        for (char t : targets) {
            targetMap[t] = true;
        }

        int len = source.length();
        StringBuilder sb = new StringBuilder(len);
        boolean modified = false;

        // 2. 단일 순회 치환 로직
        for (int i = 0; i < len; i++) {
            char c = source.charAt(i);
            if (c <= maxTarget && targetMap[c]) {
                // 공백 문자열(" ")도 치환 문자열이다 — 이전에는 isBlank 라 공백으로 바꾸지 않고 지웠다
                if (replacement != null) {
                    sb.append(replacement);
                }
                modified = true;
            } else {
                sb.append(c);
            }
        }

        // 3. 수정된 사항이 없다면 원본 반환 (메모리 절약)
        return modified ? sb.toString() : source;
    }

    /**
     * Removes all occurrences of specified characters from the source string.
     * <p>
     * This is a convenience wrapper for {@link #replaceChars(String, String, char...)}
     * with an empty replacement.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 원본 문자열에서 지정된 여러 개의 문자들을 모두 제거합니다.
     *
     * @param source  The original string | 원본 문자열
     * @param targets Characters to be removed (varargs) | 제거할 문자들 (가변 인자)
     * @return The resulting string with target characters removed | 대상 문자들이 제거된 문자열
     */
    public static String removeChars(String source, char... targets) {
        return replaceChars(source, "", targets);
    }

    // 단어 경계: 소문자·숫자 뒤 대문자, 대문자 약어 끝(HTTPServer → HTTP|Server), 구분자(- _ 공백 .)
    private static final String SPLIT_REGEX = "(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|[-_\\s.]+";

    /**
     * Capitalizes the first letter of a string and lowers the rest.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 문자열의 첫 글자를 대문자로, 나머지를 소문자로 변환합니다.
     *
     * @param str The string to process
     * @return Formatted string
     */
    private static String capitalizeFirstLetter(String str) {
        if (str == null || str.isBlank())
            return str;
        if (str.length() == 1)
            return str.toUpperCase(Locale.ROOT);
        return str.substring(0, 1).toUpperCase(Locale.ROOT) + str.substring(1).toLowerCase(Locale.ROOT);
    }

    /**
     * Converts a string to PascalCase (e.g., "hello_world" to "HelloWorld").
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 입력 문자열을 PascalCase 형식으로 변환합니다. (모든 단어의 첫 글자를 대문자로)
     *
     * @param input The original string | 원본 문자열
     * @return PascalCase string | PascalCase 문자열
     */
    public static String toPascalCase(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }

        var optionalPattern = S2Cache.getPattern(SPLIT_REGEX);
        if (optionalPattern.isEmpty())
            return input;

        Pattern pattern = optionalPattern.get();
        String[] parts = pattern.split(input.trim());

        StringBuilder result = new StringBuilder(input.length());

        for (String part : parts) {
            if (!part.isBlank()) {
                result.append(capitalizeFirstLetter(part));
            }
        }

        return result.toString();
    }

    /**
     * Converts a string to camelCase (e.g., "Hello_World" to "helloWorld").
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 입력 문자열을 camelCase 형식으로 변환합니다. (첫 단어는 소문자, 이후 단어의 첫 글자는 대문자로)
     *
     * @param input The original string | 원본 문자열
     * @return camelCase string | camelCase 문자열
     */
    public static String toCamelCase(String input) {
        if (input == null || input.isBlank())
            return "";
        String pascalCase = toPascalCase(input);

        if (pascalCase.isBlank())
            return "";
        if (pascalCase.length() == 1)
            return pascalCase.toLowerCase(Locale.ROOT);

        return Character.toLowerCase(pascalCase.charAt(0)) + pascalCase.substring(1);
    }

    /**
     * Converts a string to snake_case (e.g., "helloWorld" to "hello_world").
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 입력 문자열을 snake_case 형식으로 변환합니다. (모두 소문자, 단어 구분은 언더스코어 '_')
     *
     * @param input The original string | 원본 문자열
     * @return snake_case string | snake_case 문자열
     */
    public static String toSnakeCase(String input) {
        return joinLowerWords(input, "_");
    }

    /**
     * Converts a string to kebab-case (e.g., "helloWorld" to "hello-world").
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 입력 문자열을 kebab-case 형식으로 변환합니다. (모두 소문자, 단어 구분은 하이픈 '-')
     *
     * @param input The original string | 원본 문자열
     * @return kebab-case string | kebab-case 문자열
     */
    public static String toKebabCase(String input) {
        return joinLowerWords(input, "-");
    }

    /** 단어로 나눠 소문자로 바꾸고 구분자로 잇는다(snake_case·kebab-case 공통) */
    private static String joinLowerWords(String input, String separator) {
        if (input == null || input.isBlank()) {
            return "";
        }

        var optionalPattern = S2Cache.getPattern(SPLIT_REGEX);
        if (optionalPattern.isEmpty())
            return input;

        String[] parts = optionalPattern.get().split(input.trim());
        StringBuilder result = new StringBuilder(input.length() + parts.length);

        boolean first = true;
        for (String part : parts) {
            if (!part.isBlank()) {
                if (!first) {
                    result.append(separator);
                }
                result.append(part.toLowerCase(Locale.ROOT));
                first = false;
            }
        }

        return result.toString();
    }

    // 정규식 설명: {숫자} 또는 {숫자|조사패턴} 추출
    // Group 1: 숫자(인덱스), Group 2: 파이프(|) 뒤의 문자열 전체
    // Group 2 에서 '{' 도 제외한다 — 닫히지 않은 "{0|" 가 이어질 때 시작점마다 끝까지 훑어 제곱 시간이 걸리지 않도록
    private static final Pattern MESSAGE_PLACEHOLDER = Pattern.compile("\\{(\\d+)(?:\\|([^{}]+))?\\}");

    /** 영어 뒤의 조사를 고를지의 기본값(앱 전체). 호출마다 적은 값이 우선한다 */
    private static volatile boolean guessEnglishJosa = false;

    /**
     * Sets, for the whole application, whether a postposition is also picked for words that end in English letters or {@code %}.
     * <p>
     * Off by default, so English gets the dual form ({@code "API은(는)"}). Once on, {@link #appendJosa(String, String)},
     * {@link #formatMessage(String, Object...)} and everything built on them, including validation messages, pick one
     * ({@code "API는"}). A call that passes {@code guessEnglish} itself is not affected. Set it once at startup; with Spring Boot,
     * {@code s2.validator.guess-english-josa=true} does the same.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 영어나 {@code %} 로 끝나는 말 뒤의 조사도 고를지를 앱 전체에 정합니다.
     * <p>
     * 처음 값은 꺼짐이라 영어 뒤에는 병기형({@code "API은(는)"})이 붙습니다. 켜면 {@link #appendJosa(String, String)},
     * {@link #formatMessage(String, Object...)} 와 이를 쓰는 모든 문구(검증 메시지 포함)가 하나를 고릅니다({@code "API는"}).
     * {@code guessEnglish} 를 직접 적은 호출은 그 값을 따릅니다. 앱이 시작할 때 한 번 정하십시오. Spring Boot 에서는
     * {@code s2.validator.guess-english-josa=true} 로도 됩니다.
     * </p>
     *
     * @param guessEnglish {@code true} to guess how English is read, {@code false} for the dual form | 영어를 읽는 소리를 짐작하려면 {@code true}, 병기형으로 두려면 {@code false}
     * @see #appendJosa(String, String, boolean)
     * @since 2.4.0
     */
    public static void setGuessEnglishJosa(boolean guessEnglish) {
        guessEnglishJosa = guessEnglish;
    }

    /**
     * Returns the application-wide default set by {@link #setGuessEnglishJosa(boolean)}.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link #setGuessEnglishJosa(boolean)} 로 정한 앱 전체의 기본값을 돌려줍니다.
     *
     * @return {@code true} if English is guessed by default | 기본으로 영어를 짐작하면 {@code true}
     * @since 2.4.0
     */
    public static boolean isGuessEnglishJosa() {
        return guessEnglishJosa;
    }

    /**
     * Formats a message template by substituting indexed placeholders and automatically completing Korean postpositions.
     * <p>
     * Supports plain placeholders ({@code {0}}) and automated postposition modifiers (e.g., {@code {0|이}}, {@code {0|을}},
     * {@code {0|은}}, {@code {0|로}}). Specifying any representative postposition (e.g., {@code {0|이}}) automatically
     * analyzes the preceding word's final consonant (batchim) and selects the grammatically correct particle
     * from the corresponding group (e.g., choosing between "이" and "가").
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 메시지 템플릿의 인덱스({0}) 및 조사 자동 완성 구문({0|이}, {0|을}, {0|은}, {0|로} 등)을 분석하여 값을 치환합니다.
     * <p>
     * 관련된 조사군 중 하나의 조사만 지정하더라도 앞 단어의 받침 유무를 분석하여 알맞은 조사를 자동으로 완성합니다.
     * <ul>
     * <li>예: <code>{0|이}</code>만 붙여도 앞 단어가 "사과"이면 "사과가", "책"이면 "책이"처럼 "이/가" 중에서 알맞은 조사가 자동으로 완성됩니다.</li>
     * <li>예: <code>{0|을}</code>만 붙여도 앞 단어가 "총괄"이면 "총괄을", "책임자"이면 "책임자를"처럼 "을/를" 중에서 알맞은 조사가 자동으로 완성됩니다.</li>
     * <li>예: <code>{0|로}</code>만 붙여도 앞 단어가 "총괄"이면 "총괄로"('ㄹ' 받침 예외 자동 처리), "집"이면 "집으로"처럼 "으로/로" 중에서 알맞은 조사가 자동으로 완성됩니다.</li>
     * </ul>
     * 하나의 조사만 적으면 되므로 "이/가", "을/를"처럼 쌍으로 표기할 때 발생할 수 있는 오타(예: "이/로", "을/가") 걱정 없이 안전하고 간결하게 사용할 수 있습니다.
     * </p>
     *
     * <pre>{@code
     * S2StringUtil.formatMessage("{0|이} {1|을} 방문함", "사과", "창고"); // "사과가 창고를 방문함"
     * S2StringUtil.formatMessage("{0|로} 배정함", "총괄");            // "총괄로 배정함" ('ㄹ' 받침 예외 자동 처리)
     * }</pre>
     *
     * @param template The message template containing placeholders
     * @param args     Arguments for substitution
     * @return The formatted message string
     */
    public static String formatMessage(String template, Object... args) {
        return formatMessage(guessEnglishJosa, template, args);
    }

    /**
     * Same as {@link #formatMessage(String, Object...)}, with the choice for values that end in English letters made for this call
     * instead of by {@link #setGuessEnglishJosa(boolean)}.
     * <p>
     * With {@code guessEnglish}, {@code {0|은}} turns {@code "API"} into {@code "API는"} instead of the dual form {@code "API은(는)"}.
     * See {@link #appendJosa(String, String, boolean)} for how the reading is guessed.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@link #formatMessage(String, Object...)} 와 같고, 영어로 끝나는 값 뒤의 조사를 고를지를 {@link #setGuessEnglishJosa(boolean)} 대신
     * 이 호출에만 정합니다.
     * <p>
     * {@code guessEnglish} 가 {@code true} 이면 {@code {0|은}} 이 {@code "API"} 를 병기형 {@code "API은(는)"} 대신 {@code "API는"} 으로 바꿉니다.
     * 읽는 소리를 짐작하는 방법은 {@link #appendJosa(String, String, boolean)} 를 보십시오.
     * </p>
     *
     * <pre>{@code
     * S2StringUtil.formatMessage(true, "{0|로} 로그인", "Google");   // "Google로 로그인"
     * S2StringUtil.formatMessage(true, "{0|로} 로그인", "Facebook"); // "Facebook으로 로그인"
     * }</pre>
     *
     * @param guessEnglish {@code true} to guess how English is read, {@code false} for the dual form | 영어를 읽는 소리를 짐작하려면 {@code true}, 병기형으로 두려면 {@code false}
     * @param template     The message template containing placeholders | 치환할 메시지 템플릿
     * @param args         Arguments for substitution | 치환할 값
     * @return The formatted message string | 완성된 메시지
     * @since 2.4.0
     */
    public static String formatMessage(boolean guessEnglish, String template, Object... args) {
        // guessEnglish 를 맨 앞에 둔 까닭: template 뒤에 두면 true 를 값으로 넣던 formatMessage("{0}", true) 가 이 메서드로 바뀐다
        if (template == null || args == null || args.length == 0) {
            return template;
        }

        Matcher matcher = MESSAGE_PLACEHOLDER.matcher(template);

        // 초기 용량 최적화: 템플릿 길이 + (인자 개수 * 12)
        // 비트 연산 (args.length << 3) + (args.length << 2) 은 args.length * 12와 동일하며 미세하게 빠름
        StringBuilder sb = new StringBuilder(template.length() + (args.length << 3) + (args.length << 2));

        while (matcher.find()) {
            // 1. 인덱스 수동 파싱 (Integer.parseInt 보다 미세하게 빠름)
            String indexStr = matcher.group(1);
            if (indexStr.length() > 9) {
                continue; // int 범위를 넘는 인덱스는 인자가 없는 것으로 본다
            }
            int index = 0;
            for (int i = 0, len = indexStr.length(); i < len; i++) {
                index = index * 10 + (indexStr.charAt(i) - '0');
            }

            if (index >= args.length)
                continue;

            // 2. 값 확보 및 조사 패턴 확인
            Object arg = args[index];
            String value = arg == null ? "" : String.valueOf(arg);
            String josaPattern = matcher.group(2);

            // 3. 치환 문자열 결정 (조사 패턴이 있으면 appendJosa 호출)
            String replacement = josaPattern != null && !josaPattern.isBlank()
                    ? appendJosa(value, josaPattern, guessEnglish)
                    : value;

            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);

        return sb.toString();
    }

    /** Josa rule: batchim form, no-batchim form, ㄹ-special flag, dual display form. */
    private record JosaRule(String batchim, String noBatchim, boolean rieulSpecial, String dualForm) {
    }

    /** Postposition rule lookup map. Maps each particle to its rule. */
    private static final java.util.Map<String, JosaRule> JOSA_RULES;
    static {
        var rules = new java.util.HashMap<String, JosaRule>();
        JosaRule r;

        r = new JosaRule("을", "를", false, "을(를)");
        rules.put("을", r);
        rules.put("를", r);

        r = new JosaRule("이", "가", false, "이(가)");
        rules.put("이", r);
        rules.put("가", r);

        r = new JosaRule("은", "는", false, "은(는)");
        rules.put("은", r);
        rules.put("는", r);

        r = new JosaRule("과", "와", false, "과(와)");
        rules.put("과", r);
        rules.put("와", r);

        r = new JosaRule("으로", "로", true, "(으)로");
        rules.put("으로", r);
        rules.put("로", r);

        r = new JosaRule("으로부터", "로부터", true, "(으)로부터");
        rules.put("으로부터", r);
        rules.put("로부터", r);

        r = new JosaRule("이나", "나", false, "(이)나");
        rules.put("이나", r);
        rules.put("나", r);

        r = new JosaRule("이란", "란", false, "(이)란");
        rules.put("이란", r);
        rules.put("란", r);

        r = new JosaRule("아", "야", false, "아(야)");
        rules.put("아", r);
        rules.put("야", r);

        r = new JosaRule("이어", "여", false, "이어(여)");
        rules.put("이어", r);
        rules.put("여", r);

        r = new JosaRule("이에", "예", false, "이에(예)");
        rules.put("이에", r);
        rules.put("예", r);

        r = new JosaRule("이며", "며", false, "(이)며");
        rules.put("이며", r);
        rules.put("며", r);

        r = new JosaRule("이든", "든", false, "(이)든");
        rules.put("이든", r);
        rules.put("든", r);

        r = new JosaRule("이라", "라", false, "(이)라");
        rules.put("이라", r);
        rules.put("라", r);

        r = new JosaRule("이라고", "라고", false, "(이)라고");
        rules.put("이라고", r);
        rules.put("라고", r);

        r = new JosaRule("이랑", "랑", false, "(이)랑");
        rules.put("이랑", r);
        rules.put("랑", r);

        JOSA_RULES = java.util.Map.copyOf(rules);
    }

    /**
     * Holds the resolved target character for postposition selection, along with classification flags.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 조사 선택을 위해 분석된 대상 문자와 분류 플래그를 담는 내부 결과 객체입니다.
     */
    private static final class TargetCharResult {
        final char ch;
        final boolean isKorean;
        final boolean isNumber;
        final String trimmedWord;

        TargetCharResult(char ch, boolean isKorean, boolean isNumber, String trimmedWord) {
            this.ch = ch;
            this.isKorean = isKorean;
            this.isNumber = isNumber;
            this.trimmedWord = trimmedWord;
        }
    }

    /**
     * Resolves the target character used for postposition (Josa) selection.
     * <ol>
     *   <li>Leading/trailing whitespace is trimmed.</li>
     *   <li><b>Quotation marks</b> ({@code " "}, {@code ' '}, 「」, 『』, 〈〉, {@code <>}, 《》):
     *     <ul>
     *       <li>Quotation marks wrap titles, proper nouns, or emphasized words. The entire content functions
     *           as the principal noun phrase, so the <b>last character inside the quote</b> is used for
     *           batchim detection.
     *           (e.g. {@code "수박"을}, {@code '사과'를}, {@code 「처리방침」을}, {@code 『가이드』를})</li>
     *     </ul>
     *   </li>
     *   <li><b>Parentheses/brackets</b> ({@code ()}, {@code []}, <code>{}</code>, 【】, 〔〕, and full-width equivalents):
     *     <ul>
     *       <li>Per the National Institute of Korean Language (국립국어원) norms, parenthesized content is
     *           supplementary. The <b>last character before the opening bracket</b> is used first.
     *           (Bracket-removal test: "수임인(이승수)을" → "수임인을" [OK]; "수임인(이승수)를" → "수임인를" [ungrammatical])</li>
     *       <li>Fallback: if the string starts with a bracket (no word before it), the last character
     *           inside is used.
     *           (e.g. {@code "[공지사항]이"}, {@code "[안내]가"})</li>
     *     </ul>
     *   </li>
     *   <li>Nested or repeated marks are unwrapped one layer at a time ({@code 수임인(이승수(대표))을}).</li>
     *   <li>Otherwise the last character of the trimmed word is used.</li>
     * </ol>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 조사 결합을 위해 기준이 되는 마지막 음절/문자를 추출합니다.
     * <ol>
     *   <li>앞뒤 공백을 trim 처리합니다.</li>
     *   <li><b>닫는 인용부호</b>로 끝나는 경우:
     *     <ul>
     *       <li>대상: 큰따옴표({@code “ ”}), 작은따옴표({@code ‘ ’}), 홈낫표(「」), 겹낫표(『』),
     *               홈화살괄호(〈〉, {@code <>}), 겹화살괄호(《》)</li>
     *       <li>인용부호 내부의 내용 전체가 하나의 주된 체언으로 기능하므로 <b>'부호 내부의 마지막 글자'</b> 기준으로 조사를 결정합니다.</li>
     *       <li>예: {@code “수박”을}, {@code ‘사과’를}, {@code 「개인정보 처리방침」을}, {@code 『연구 가이드』를}</li>
     *     </ul>
     *   </li>
     *   <li><b>닫는 괄호</b>로 끝나는 경우:
     *     <ul>
     *       <li>대상: 소괄호, 대괄호, 중괄호, 렌티큐러 괄호(【】), 귀괄호(〔〕)</li>
     *       <li>국립국어원 문법 규범에 따라 <b>'괄호 앞의 본말(주요 명사)'</b> 기준으로 조사를 결정합니다.
     *           (괄호 생략 검증: "수임인(이승수)을" → "수임인을"[O] vs "수임인(이승수)를" → "수임인를"[X 비문])</li>
     *       <li>예외: 괄호 앞 단어가 없는 경우 (예: "[공지사항]", "(안내)") 안쪽 글자 기준</li>
     *     </ul>
     *   </li>
     *   <li>부호가 겹치거나 이어지면 한 겹씩 벗깁니다 (예: {@code 수임인(이승수(대표))을})</li>
     *   <li>일반 단어인 경우 마지막 글자 기준</li>
     * </ol>
     */
    private static TargetCharResult resolveTargetChar(String text, boolean guessEnglish) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isBlank()) {
            return null;
        }

        // 부호를 한 겹씩 벗겨 기준 글자가 든 부분으로 좁힌다("계약서(초안)" → 계약서(초안) → 계약서).
        // 입력이 괄호로만 길게 이어져도 겹마다 전체를 훑느라 오래 걸리지 않도록 겹 수를 제한한다
        String word = trimmed;
        for (int i = 0; i < MAX_MARK_DEPTH; i++) {
            String inner = unwrapClosingMark(word);
            if (inner == null) {
                break;
            }
            word = inner;
        }
        char ch = word.charAt(word.length() - 1);
        if (guessEnglish && isEnglish(ch)) {
            ch = guessEnglishReading(word); // 끝소리가 같은 한글로 바꿔, 받침과 'ㄹ' 예외를 한글과 똑같이 판별한다
        } else if (guessEnglish && ch == '%') {
            ch = '트'; // 퍼센트로 읽든 프로로 읽든 받침이 없다
        }
        return new TargetCharResult(ch, isKorean(ch), isNumber(ch), trimmed);
    }

    /** 철자로 짐작하면 틀리는 흔한 낱말 → 한글로 읽은 끝 글자. 대문자(APP)도 글자 이름이 아니라 낱말로 읽는다 */
    private static final java.util.Map<String, Character> ENGLISH_IRREGULARS = java.util.Map.ofEntries(
            java.util.Map.entry("app", '앱'), java.util.Map.entry("web", '웹'), java.util.Map.entry("up", '업'),
            java.util.Map.entry("talk", '톡'), java.util.Map.entry("template", '릿'), java.util.Map.entry("check", '크'),
            java.util.Map.entry("hub", '브'), java.util.Map.entry("github", '브'), java.util.Map.entry("bit", '트'),
            java.util.Map.entry("theme", '마'), java.util.Map.entry("zip", '집'), java.util.Map.entry("net", '넷'),
            java.util.Map.entry("ldap", '댑'), java.util.Map.entry("jar", '자'), java.util.Map.entry("war", '워'),
            java.util.Map.entry("big", '빅'), java.util.Map.entry("bag", '백'), java.util.Map.entry("postech", '텍'),
            java.util.Map.entry("kitech", '텍'));

    /** 숫자 뒤에서 이름으로 읽는 단위: 그램(5kg, 그룹 1), 미터(30cm), 리터(500mL) */
    private static final Pattern METRIC_UNIT = Pattern.compile("[0-9] ?[ckmn\u00B5\u03BC]?(?:(g)|m|[lL])$");

    private static final Pattern ENGLISH_VOWEL = Pattern.compile("[aeiouy]");

    /** 네 글자 이하 대문자라도 약어가 아니라 낱말로 읽는 철자: NAME, FILE, TYPE, USER */
    private static final Pattern UPPERCASE_WORD = Pattern.compile("(?:[aeiouy][lmn]e|type|..[eo]r)$");

    /** 한글로 적을 때 받침('ㄹ' 제외)이 되는 끝소리 */
    private static final Pattern ENGLISH_BATCHIM = Pattern.compile(
            "(?:[mn]e?|ng|mb" // team, phone, spring, climb
                    + "|ck|ook|out|type" // block, book, layout, prototype
                    + "|[aeiou](?:b|c|pp?)" // tab, music, map
                    + "|(?<![aeiou])[aeiou](?:tt?|k)" // chat, tiktok. 모음이 둘이면 받침이 없다(sheet → 시트)
                    + ")$");

    /**
     * 영문자로 끝나는 말을 한글로 읽은 끝 글자를 철자로 짐작한다. 받침 유무와 'ㄹ' 여부만 쓰이므로, 낱말마다의 실제 글자 대신
     * 끝소리의 종류가 같은 글자(받침 없음 '이', 'ㄹ' '엘', 그 밖의 받침 '엔')를 돌려준다.
     */
    private static char guessEnglishReading(String word) {
        Matcher unit = METRIC_UNIT.matcher(word);
        if (unit.find()) {
            return unit.group(1) != null ? '램' : '터';
        }

        // 마지막 낱말만 본다: myAPI → API, documentId → Id, e-mail → mail
        int start = word.length() - 1;
        boolean upper = isUpperEnglish(word.charAt(start));
        while (start > 0 && isEnglish(word.charAt(start - 1)) && isUpperEnglish(word.charAt(start - 1)) == upper) {
            start--;
        }
        if (!upper && start > 0 && isUpperEnglish(word.charAt(start - 1))) {
            start--;
        }
        String last = word.substring(start).toLowerCase(java.util.Locale.ROOT);

        Character irregular = ENGLISH_IRREGULARS.get(last);
        if (irregular != null) {
            return irregular;
        }

        // 글자 이름으로 읽는 말: 두 글자 이하(ID, js), 네 글자 이하 대문자(API, HTML), 모음이 없는 말(pdf)
        int length = last.length();
        if (length <= 2 || upper && length <= 4 && !UPPERCASE_WORD.matcher(last).find() || !ENGLISH_VOWEL.matcher(last).find()) {
            return switch (last.charAt(length - 1)) {
                case 'l', 'r' -> '엘'; // 엘, 알
                case 'm', 'n' -> '엔'; // 엠, 엔
                default -> '이';
            };
        }

        if (last.endsWith("l") || last.endsWith("le")) {
            return '엘'; // email, file
        }
        return ENGLISH_BATCHIM.matcher(last).find() ? '엔' : '이';
    }

    private static boolean isEnglish(char c) {
        return c >= 'a' && c <= 'z' || isUpperEnglish(c);
    }

    private static boolean isUpperEnglish(char c) {
        return c >= 'A' && c <= 'Z';
    }

    /** 조사 기준 글자를 찾을 때 벗기는 인용부호·괄호의 최대 겹 수 */
    private static final int MAX_MARK_DEPTH = 8;

    /**
     * 닫는 인용부호나 괄호로 끝나는 단어에서 조사의 기준이 되는 부분을 돌려준다: 인용부호는 안쪽(비었으면 앞말), 괄호는 앞말(없으면 안쪽).
     * 닫는 부호로 끝나지 않거나 짝·내용이 없으면 null.
     */
    private static String unwrapClosingMark(String word) {
        boolean isQuote = false;
        int openIdx = -1;

        switch (word.charAt(word.length() - 1)) {
            // === Quotation marks (인용부호) ===
            case '"':
            case '\u201D': // ”
                isQuote = true;
                openIdx = Math.max(word.lastIndexOf('"', word.length() - 2), word.lastIndexOf('\u201C'));
                break;
            case '\'':
            case '\u2019': // ’
                isQuote = true;
                openIdx = Math.max(word.lastIndexOf('\'', word.length() - 2), word.lastIndexOf('\u2018'));
                break;
            case '\u300D': // 」
                isQuote = true;
                openIdx = matchingOpen(word, "\u300C", "\u300D"); // 「
                break;
            case '\u300F': // 』
                isQuote = true;
                openIdx = matchingOpen(word, "\u300E", "\u300F"); // 『
                break;
            case '\u3009': // 〉
                isQuote = true;
                openIdx = matchingOpen(word, "\u3008", "\u3009"); // 〈
                break;
            case '>':
                isQuote = true;
                openIdx = matchingOpen(word, "<", ">");
                break;
            case '\u300B': // 》
                isQuote = true;
                openIdx = matchingOpen(word, "\u300A", "\u300B"); // 《
                break;

            // === Parentheses / Brackets (괄호부호) ===
            case ')':
            case '\uFF09': // ）
                openIdx = matchingOpen(word, "(\uFF08", ")\uFF09");
                break;
            case ']':
            case '\uFF3D': // ］
                openIdx = matchingOpen(word, "[\uFF3B", "]\uFF3D");
                break;
            case '}':
            case '\uFF5D': // ｝
                openIdx = matchingOpen(word, "{\uFF5B", "}\uFF5D");
                break;
            case '\u3011': // 】
                openIdx = matchingOpen(word, "\u3010", "\u3011"); // 【
                break;
            case '\u3015': // 〕
                openIdx = matchingOpen(word, "\u3014", "\u3015"); // 〔
                break;
            default:
                break;
        }
        if (openIdx == -1) {
            return null;
        }

        String inside = word.substring(openIdx + 1, word.length() - 1).trim();
        String before = word.substring(0, openIdx).trim();
        // Quotation: inside-first | 인용부호: 부호 안쪽 우선
        // Brackets: before-first, inside-fallback | 괄호: 앞말 우선, 없을 때만 안쪽
        String first = isQuote ? inside : before;
        String second = isQuote ? before : inside;
        return !first.isBlank() ? first : !second.isBlank() ? second : null;
    }

    /** 마지막 글자인 닫는 부호와 짝이 맞는 여는 부호의 위치. 짝이 맞지 않으면 마지막 여는 부호, 없으면 -1 */
    private static int matchingOpen(String word, String opens, String closes) {
        int depth = 0;
        int lastOpen = -1;
        for (int i = word.length() - 1; i >= 0; i--) {
            char c = word.charAt(i);
            if (closes.indexOf(c) >= 0) {
                depth++;
            } else if (opens.indexOf(c) >= 0) {
                if (--depth == 0) {
                    return i;
                }
                if (lastOpen == -1) {
                    lastOpen = i;
                }
            }
        }
        return lastOpen;
    }

    /**
     * Checks if the character is a Korean syllable (U+AC00–U+D7A3). | 한글 완성형 음절(AC00~D7A3) 여부를 확인합니다.
     */
    private static boolean isKorean(char c) {
        return c >= 0xAC00 && c <= 0xD7A3;
    }

    /**
     * Checks if the character is an ASCII digit ({@code '0'–'9'}). | ASCII 숫자('0'~'9') 여부를 확인합니다.
     */
    private static boolean isNumber(char c) {
        return c >= '0' && c <= '9';
    }

    /**
     * Automatically completes and attaches the appropriate Korean postposition (Josa) to a word.
     * <p>
     * By providing any single postposition from a pair (e.g., "이", "가", "을", "를", "은", "는", "로", "으로"),
     * this method identifies the corresponding postposition group and automatically selects the grammatically
     * correct postposition based on whether the preceding word ends with a final consonant (batchim).
     * For example, passing "이" will result in "사과가" for "사과" and "책이" for "책".
     * Includes specialized logic for the "ㄹ" batchim exception (e.g., "서울로", "총괄로" instead of "서울으로").
     * </p>
     * <p>
     * Leading/trailing whitespace is trimmed from the input. If the word ends with parentheses or brackets,
     * the character inside (or before) the brackets is used for batchim detection via {@code resolveTargetChar}.
     * When the target character cannot be determined (e.g. Latin letters, symbols), the dual form is appended
     * without surrounding brackets (e.g. {@code "ID은(는)"}).
     * {@link #setGuessEnglishJosa(boolean)} (whole application) or {@link #appendJosa(String, String, boolean)} (one call) can
     * guess the particle for Latin letters.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 단어 뒤에 붙을 조사를 마지막 글자의 받침 유무에 따라 자동으로 완성하여 결합합니다.
     * <p>
     * 관련된 조사 중 하나의 조사(예: "이", "가", "을", "를", "은", "는", "로", "으로" 등)만 넘겨주면,
     * 앞 단어의 받침 유무를 분석하여 해당 조사군 중 알맞은 조사를 자동으로 붙여줍니다.
     * <ul>
     * <li>예: "이"만 넣어도 "사과" 뒤에는 "사과가", "책" 뒤에는 "책이"로 "이/가" 중 알맞은 조사가 완성됩니다.</li>
     * <li>예: "을"만 넣어도 "총괄" 뒤에는 "총괄을", "책임자" 뒤에는 "책임자를"로 "을/를" 중 알맞은 조사가 완성됩니다.</li>
     * <li>예: "으로" 또는 "로"만 넣어도 "총괄" 뒤에는 "총괄로"('ㄹ' 종성 예외), "집" 뒤에는 "집으로"로 알맞게 완성됩니다.</li>
     * </ul>
     * 입력 앞뒤의 공백은 trim 처리됩니다. 괄호/대괄호로 끝나는 경우 {@code resolveTargetChar}를 통해
     * 괄호 안 또는 앞의 문자를 기준으로 받침을 판별합니다.
     * 판별이 불가능한 경우(영문, 특수문자 등) 대괄호 없이 병기형을 결합합니다 (예: {@code "ID은(는)"}).
     * 영문도 짐작해서 고르려면 {@link #setGuessEnglishJosa(boolean)}(앱 전체)나 {@link #appendJosa(String, String, boolean)}(그 호출만)를 쓰십시오.
     * </p>
     *
     * @param word The target word (e.g., "사과", "총괄") | 대상 단어 (예: "사과", "총괄")
     * @param josa The postposition to apply (e.g., "이", "을", "은", "로") | 적용할 조사 (예: "이", "을", "은", "로")
     * @return The combined string with its correct postposition | 알맞은 조사가 결합된 문자열
     */
    public static String appendJosa(String word, String josa) {
        return appendJosa(word, josa, guessEnglishJosa);
    }

    /**
     * Attaches a postposition, deciding for this call whether to pick it for words that end in English letters
     * ({@link #setGuessEnglishJosa(boolean)} is not used).
     * <p>
     * With {@code guessEnglish} set to {@code false} English gets the dual form
     * ({@code "API은(는)"}). With {@code true} the particle follows how the word is usually read in Korean, guessed from its spelling:
     * </p>
     * <ul>
     * <li>Abbreviations are read letter by letter: up to four capitals ({@code API}, {@code HTML}), up to two letters ({@code id})
     * and words without a vowel ({@code pdf}).</li>
     * <li>Other words follow their final sound ({@code Team}, {@code Project}). Only the last part of a joined name counts
     * ({@code GitHub} → {@code Hub}).</li>
     * <li>Right after a number, grams, meters and liters are read as units ({@code 5kg}, {@code 30cm}, {@code 500mL}).</li>
     * <li>{@code %} has no final consonant however it is read ({@code 100%는}).</li>
     * </ul>
     * <p>
     * It is a guess: about 3 in 100 loanwords of a Korean dictionary came out wrong. Keep the dual form where a wrong particle is not acceptable.
     * Korean and numbers are handled the same way either way, and other symbols and scripts keep the dual form.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 조사를 붙이며, 영어로 끝나는 말 뒤의 조사를 고를지를 이 호출에만 정합니다({@link #setGuessEnglishJosa(boolean)} 의 값은 쓰지 않음).
     * <p>
     * {@code guessEnglish} 가 {@code false} 이면 영어 뒤에는 병기형({@code "API은(는)"})이 붙습니다.
     * {@code true} 이면 보통 한글로 읽는 소리를 철자로 짐작해 고릅니다.
     * </p>
     * <ul>
     * <li>약어는 글자 이름으로 읽습니다: 네 글자 이하 대문자({@code API}, {@code HTML}), 두 글자 이하({@code id}), 모음이 없는 말({@code pdf}).</li>
     * <li>그 밖의 낱말은 끝소리를 따릅니다({@code Team}, {@code Project}). 붙여 쓴 이름은 마지막 낱말만 봅니다({@code GitHub} → {@code Hub}).</li>
     * <li>숫자 바로 뒤의 그램·미터·리터는 단위로 읽습니다({@code 5kg}, {@code 30cm}, {@code 500mL}).</li>
     * <li>{@code %} 는 어떻게 읽어도 받침이 없습니다({@code 100%는}).</li>
     * </ul>
     * <p>
     * 짐작이므로 틀릴 수 있습니다. 사전에 실린 외래어로 견주면 100개 중 3개쯤 틀립니다. 틀린 조사가 나오면 안 되는 곳에는 병기형을 쓰십시오.
     * 한글과 숫자는 어느 쪽이든 결과가 같고, 그 밖의 기호와 다른 나라 글자는 {@code true} 여도 병기형입니다.
     * </p>
     *
     * <pre>{@code
     * S2StringUtil.appendJosa("API", "은", true);      // "API는"  (에이피아이)
     * S2StringUtil.appendJosa("URL", "은", true);      // "URL은"  (유알엘)
     * S2StringUtil.appendJosa("Google", "로", true);   // "Google로"  (구글, 'ㄹ' 받침 예외)
     * S2StringUtil.appendJosa("Facebook", "로", true); // "Facebook으로"  (페이스북)
     * }</pre>
     *
     * @param word         The target word | 대상 단어
     * @param josa         The postposition to apply (e.g., "이", "을", "은", "로") | 적용할 조사 (예: "이", "을", "은", "로")
     * @param guessEnglish {@code true} to guess how English is read, {@code false} for the dual form | 영어를 읽는 소리를 짐작하려면 {@code true}, 병기형으로 두려면 {@code false}
     * @return The combined string with its postposition | 조사가 결합된 문자열
     * @since 2.4.0
     */
    public static String appendJosa(String word, String josa, boolean guessEnglish) {
        if (word == null || word.isBlank() || josa == null || josa.isBlank()) {
            return word;
        }

        TargetCharResult target = resolveTargetChar(word, guessEnglish);
        if (target == null) {
            return word; // 제어 문자뿐이라 붙일 단어가 없음
        }
        String trimmed = target.trimmedWord;
        JosaRule rule = JOSA_RULES.get(josa);

        if (target.isKorean || target.isNumber) {
            boolean wordHasBatchim = hasBatchim(target.ch);

            if (rule != null) {
                // Identify the particle group and select the correct form based on batchim | 조사군을 식별하고, 받침 유무에 따라 적합한 조사로 자동 완성
                String targetJosa = wordHasBatchim ? rule.batchim : rule.noBatchim;

                // [Special exception] 'ㄹ' batchim → "로" for 으로/로 group (Korean ㄹ, digits 1, 7, 8)
                // [특수 예외] '으로/로' 계열: 종성이 'ㄹ'인 경우(한글 및 숫자 1, 7, 8) "로" 선택
                if (rule.rieulSpecial && wordHasBatchim && isRieulBatchim(target.ch)) {
                    targetJosa = rule.noBatchim; // "로", "로부터"
                }

                return trimmed + targetJosa;
            }

            // Fixed particle not in the lookup (e.g. "의", "에", "도", "만"): append as is | 목록에 없는 고정 조사: 그대로 결합
            return trimmed + josa;
        }

        // Undeterminable (Latin letters, symbols): append the dual form (without brackets)
        String dualForm = rule != null ? rule.dualForm : josa;
        return trimmed + dualForm;
    }

    /**
     * Checks if the character has a 'ㄹ' (rieul) final consonant (Korean syllables and digits 1, 7, 8).
     * | 문자의 종성이 'ㄹ' 받침인지 확인합니다. (한글 및 숫자 1, 7, 8)
     */
    private static boolean isRieulBatchim(char c) {
        if (c >= 0xAC00 && c <= 0xD7A3) {
            return (c - 0xAC00) % 28 == 8;
        }
        return c == '1' || c == '7' || c == '8';
    }

    /**
     * Checks if the last character of the string has a Korean final consonant (Batchim).
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 문자열의 마지막 글자에 받침이 있는지 확인합니다.
     * <p>
     * 주로 조사 자동 완성('은', '을', '이', '로' 등) 시 단어의 종성 유무를 파악하기 위해 사용합니다.
     * </p>
     *
     * @param text The text to check
     * @return {@code true} if it has a batchim, {@code false} otherwise
     */
    public static boolean hasBatchim(String text) {
        TargetCharResult target = resolveTargetChar(text, false);
        if (target == null || (!target.isKorean && !target.isNumber)) {
            return false;
        }
        return hasBatchim(target.ch);
    }

    /**
     * Checks if the given character has a Korean final consonant (Batchim).
     * <p>
     * For modern Korean syllables (U+AC00–U+D7A3), the final consonant index is computed as
     * {@code (charCode - 0xAC00) % 28 > 0}. For digits, those whose Korean reading ends with
     * a batchim (0, 1, 3, 6, 7, 8) return {@code true}.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 지정된 문자에 한글 받침(종성)이 있는지 확인합니다.
     * <p>
     * 현대 한글 유니코드(AC00~D7A3) 공식에 따라 문자의 종성 인덱스를 계산하여 판별합니다.
     * 계산식: {@code (문자 코드 - 0xAC00) % 28 > 0}
     * </p>
     *
     * @param c The character to check | 확인할 문자 (한글 한 글자)
     * @return {@code true} if it has a batchim, {@code false} otherwise | 한글 받침이 있으면 true, 아니면 false
     */
    public static boolean hasBatchim(char c) {
        // 1. 한글 판별
        if (c >= 0xAC00 && c <= 0xD7A3) {
            return (c - 0xAC00) % 28 > 0;
        }

        // 2. 숫자 판별 (받침이 있는 숫자: 0, 1, 3, 6, 7, 8)
        // 0(영), 1(일), 3(삼), 6(육), 7(칠), 8(팔)
        if (c >= '0' && c <= '9') {
            return switch (c) {
                case '0', '1', '3', '6', '7', '8' -> true;
                default -> false;
            };
        }

        // 그 외(영어, 특수문자 등)는 받침이 없다고 가정하는 것이 보통 안전함
        return false;
    }

    /**
     * 유니코드 문자열을 실제 문자열로 변환한다.
     *
     * @param unicode Unicode 문자열
     * @return 변환된 문자열
     */
    public static String decodeUnicode(String unicode) {
        if (unicode == null || unicode.isBlank()) {
            return unicode;
        }

        StringBuilder result = new StringBuilder();
        int length = unicode.length();

        for (int i = 0; i < length; i++) {
            // 현재 문자가 '\'이고 다음 문자를 확인할 수 있는 경우
            if (i < length - 1 && unicode.charAt(i) == '\\') {
                // 유니코드 이스케이프 시퀀스 체크
                if (i < length - 5 && unicode.charAt(i + 1) == 'u') {
                    String hex = unicode.substring(i + 2, i + 6);
                    // 16진수 4자리만 받는다(Integer.parseInt 는 "+1A2"·"-001" 같은 부호도 받아들임)
                    if (isHex4(hex)) {
                        result.append((char) Integer.parseInt(hex, 16));
                        i += 5; // 다음 문자로 이동
                        continue;
                    }
                    // 잘못된 유니코드 시퀀스는 원래 문자 그대로(아래에서 역슬래시를 한 번만 붙인다 — 이전에는 두 번)
                } else {
                    // 다른 이스케이프 시퀀스 처리 (\n, \t 등)
                    switch (unicode.charAt(i + 1)) {
                        case 'n':
                            result.append('\n');
                            i++;
                            break;
                        case 't':
                            result.append('\t');
                            i++;
                            break;
                        case 'r':
                            result.append('\r');
                            i++;
                            break;
                        case 'b':
                            result.append('\b');
                            i++;
                            break;
                        case 'f':
                            result.append('\f');
                            i++;
                            break;
                        case '\\':
                            result.append('\\');
                            i++;
                            break;
                        default:
                            result.append(unicode.charAt(i));
                            break;
                    }
                    continue;
                }
            }
            result.append(unicode.charAt(i));
        }

        return result.toString();
    }

    private static boolean isHex4(String s) {
        // ASCII 16진수만(Character.digit 은 전각 숫자·아라비아 숫자도 받아 "\\u００４１" 이 'A' 가 됨)
        for (int i = 0; i < 4; i++) {
            char c = s.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Removes line breaks and escapes backslashes and single quotes, so the value can be placed inside a
     * single-quoted JavaScript string literal.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 줄바꿈을 제거하고 역슬래시와 작은따옴표를 이스케이프하여, 작은따옴표로 감싼 JavaScript 문자열 안에 넣을 수 있게 합니다.
     * 역슬래시를 이스케이프하지 않으면 입력의 {@code \'} 가 따옴표를 닫아 스크립트가 주입될 수 있습니다.
     *
     * @param value String | 문자열
     * @return String without line breaks, with backslashes and single quotes escaped | 줄바꿈을 제거하고 역슬래시·작은따옴표를 이스케이프한 문자열
     */
    public static String clearNewline(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }

        int len = value.length();
        // 이스케이프 문자(\)가 추가될 것을 고려하여 약간의 여유 공간(16) 확보
        StringBuilder sb = new StringBuilder(len + 16);
        boolean modified = false;

        for (int i = 0; i < len; i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\n':
                case '\r':
                case '\u2028': // JS 줄 구분자 — 오래된 엔진에서는 문자열 안에서도 줄바꿈
                case '\u2029':
                    modified = true; // 제거 (아무것도 하지 않음)
                    break;
                case '<':
                    // 인라인 <script> 안에서 "</script>" 가 블록을 닫지 않도록(JS 문자열 값은 같은 '<')
                    sb.append("\\u003C");
                    modified = true;
                    break;
                case '\'':
                    sb.append("\\'"); // 이스케이프 치환
                    modified = true;
                    break;
                case '\\':
                    sb.append("\\\\"); // 역슬래시도 이스케이프(그렇지 않으면 입력의 \' 가 따옴표를 닫음)
                    modified = true;
                    break;
                default:
                    sb.append(c);
                    break;
            }
        }

        return modified ? sb.toString() : value;
    }

    /**
     * 문자열을 Byte 단위로 substring 한다.
     *
     * @param stringValue 문자열
     * @param beginBytes  시작 Byte
     * @param endBytes    최종 Byte
     * @return substring 된 문자열
     * @details
     *          <dl>
     *          <dd>한글의 경우 3Byte 단위로 자르지 않으면 문자열이 깨진다 → UTF-8 기준 한글은 3Byte, 알파벳이나 숫자 띄어쓰기는 1Byte 단위로 substring 한다.</dd>
     *          </dl>
     */
    public static String substringByBytes(String stringValue, int beginBytes, int endBytes) {
        if (stringValue == null || stringValue.isEmpty() || endBytes < 1) {
            return "";
        }

        if (beginBytes < 0) {
            beginBytes = 0;
        }

        var len = stringValue.length();
        var beginIndex = -1;
        var endIndex = 0;
        var curBytes = 0;

        for (int i = 0; i < len;) {
            int c = stringValue.codePointAt(i);
            int charCount = Character.charCount(c);
            int charByteSize;

            // [성능 최적화] getBytes().length 대신 유니코드 범위로 바이트 수 계산
            // 0x00 ~ 0x7F (0 ~ 127) : 1 Byte (ASCII)
            // 0x80 ~ 0x7FF (128 ~ 2047) : 2 Byte
            // 0x800 ~ 0xFFFF : 3 Byte (한글 등 대부분의 다국어)
            // 0x10000 ~ : 4 Byte (이모지 등 보충 문자 — 두 char 를 한 문자로 세어 반으로 자르지 않음)
            if (c < 0x80) {
                charByteSize = 1;
            } else if (c < 0x800) {
                charByteSize = 2;
            } else if (c < 0x10000) {
                charByteSize = 3;
            } else {
                charByteSize = 4;
            }

            // 시작 인덱스: 이 문자가 시작하는 바이트 위치가 beginBytes 이상인 첫 문자(걸쳐 있는 문자는 넣지 않음).
            // 이전에는 문자 '끝' 위치로 비교해 한 글자 앞부터 잘랐다("abc",1,3 → "abc")
            if (beginIndex == -1 && curBytes >= beginBytes) {
                beginIndex = i;
            }

            curBytes += charByteSize;

            // 종료 바이트를 초과하면 중단
            if (curBytes > endBytes) {
                break;
            } else {
                endIndex = i + charCount;
            }
            i += charCount;
        }

        // 시작 위치를 찾지 못한 경우(문자열이 너무 짧은 경우 등)
        if (beginIndex == -1) {
            return "";
        }

        return stringValue.substring(beginIndex, endIndex);
    }

    /**
     * 입력 문자열에서 제어 문자 및 유효하지 않은 문자를 제거
     */
    public static String sanitizeInput(String input) {
        if (input == null)
            return "";
        // 제어 문자 (0x00-0x1F, 0x7F) 제거
        return S2StringUtil.replaceAll(input, "[\\p{Cntrl}]", "");
    }

    /**
     * 숫자가 아닌지 확인한다.(is Not a Number)
     *
     * @param number 문자열
     * @return 숫자가 아니면(비어 있어도) true, 숫자면 false
     */
    public static boolean isNaN(String number) {
        String trimmed = number == null ? "" : number.trim();
        if (trimmed.isEmpty()) {
            return true;
        }
        try {
            // "NaN" 과 자바 숫자 리터럴 접미사("10d"·"10f")도 parseDouble 은 받아들이지만 숫자 문자열이 아니다
            char last = Character.toLowerCase(trimmed.charAt(trimmed.length() - 1));
            return Double.isNaN(Double.parseDouble(trimmed)) || last == 'd' || last == 'f';
        } catch (NumberFormatException e) {
            return true;
        }
    }

}
