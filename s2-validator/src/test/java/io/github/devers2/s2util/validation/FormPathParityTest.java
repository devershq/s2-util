package io.github.devers2.s2util.validation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * End-to-end server/client parity through the real usage path: server validator → rules JSON → form → JS validate(form).
 * <p>
 * {@link ServerClientParityTest} compares a single rule by calling the internal {@code validateCheck()} directly,
 * so it does not cover JSON serialization, form value extraction (trimming, checkbox collection), conditions,
 * or wildcard row paths. This test drives the public {@code S2Validator.validate(form, rules)} against a minimal
 * fake DOM and compares the set of invalid field paths with the server result for the same input.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 실제 사용 경로(서버 검증기 → 규칙 JSON → 폼 → JS validate(form))로 서버·클라이언트 판정 일치를 확인합니다.
 * <p>
 * {@link ServerClientParityTest}는 내부 함수 {@code validateCheck()}로 규칙 하나를 비교하므로 JSON 직렬화, 폼 값 추출(공백 제거,
 * 체크박스 수집), 조건, 와일드카드 행 경로를 거치지 않습니다. 이 시험은 최소 가짜 DOM 위에서 공개 API
 * {@code S2Validator.validate(form, rules)}를 실행하고, 같은 입력에 대한 서버 결과와 오류 필드 경로 집합을 비교합니다.
 * </p>
 */
public class FormPathParityTest {

    private static Context jsContext;

    /** A form control: name, type (text/checkbox/radio/hidden), value, checked | 폼 컨트롤: 이름, 타입, 값, 체크 여부 */
    record F(String name, String type, String value, boolean checked) {
        static F text(String name, String value) {
            return new F(name, "text", value, false);
        }

        static F checkbox(String name, String value, boolean checked) {
            return new F(name, "checkbox", value, checked);
        }
    }

    @BeforeAll
    static void setupJsEngine() throws IOException {
        jsContext = Context.newBuilder("js")
                .allowHostAccess(HostAccess.ALL)
                .option("engine.WarnInterpreterOnly", "false")
                .build();

        String jsSource;
        try (InputStream is = FormPathParityTest.class.getResourceAsStream("/META-INF/resources/s2-util/js/s2.validator.js")) {
            if (is == null) {
                throw new IOException("s2.validator.js not found on classpath");
            }
            jsSource = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        jsSource = jsSource.replaceAll("export\\s+const\\s+", "const ");
        jsSource = jsSource.replaceAll("export\\s+function\\s+", "function ");
        jsSource = jsSource.replaceAll("export\\s+default\\s+", "");
        jsSource = jsSource.replace("initS2Validator();", "// initS2Validator();");

        // Minimal fake DOM: only what S2Validator.validate(form) touches. | 최소 가짜 DOM: S2Validator.validate(form)가 사용하는 기능만
        String fakeDom = """
                var document = {
                    querySelector: function() { return null; },
                    querySelectorAll: function() { return []; },
                    documentElement: {},
                    readyState: 'complete',
                    addEventListener: function() {},
                    createElement: function() { return {}; }
                };
                var window = {};
                var MutationObserver = function() { this.observe = function() {}; };
                var console = { log: function() {}, warn: function() {}, error: function() {} };
                class HTMLFormElement {
                    constructor(elements) { this.elements = elements; this.dataset = {}; }
                    querySelectorAll(sel) {
                        if (sel === '[name]') return this.elements.filter((e) => e.name);
                        const m = sel.match(/^\\[name="(.+)"\\]$/);
                        return m ? this.elements.filter((e) => e.name === m[1]) : [];
                    }
                    querySelector(sel) { return this.querySelectorAll(sel)[0] ?? null; }
                    reportValidity() { return true; }
                }
                function Blob(parts) { this.size = unescape(encodeURIComponent(parts.join(''))).length; }
                globalThis.__makeForm = function(fieldsJson) {
                    const els = JSON.parse(fieldsJson).map((f) => ({
                        name: f.name, type: f.type, value: f.value, checked: f.checked,
                        offsetParent: {}, setCustomValidity: function() {}, addEventListener: function() {}
                    }));
                    return new HTMLFormElement(els);
                };
                """;
        jsContext.eval("js", fakeDom);
        jsContext.eval("js", jsSource + "\nglobalThis.__S2Validator = S2Validator;\n");
    }

    @AfterAll
    static void tearDown() {
        if (jsContext != null) {
            jsContext.close();
        }
    }

    static Stream<Arguments> cases() {
        return Stream.of(
                // ── 정규식 전체 일치 ──
                c("REGEX 앵커 없음(\\d+), abc123",
                        () -> b().field("code", "코드").rule(S2RuleType.REGEX, "\\d+").build(),
                        F.text("code", "abc123")),
                c("REGEX 앞 앵커만(^\\d+), 123abc",
                        () -> b().field("code", "코드").rule(S2RuleType.REGEX, "^\\d+").build(),
                        F.text("code", "123abc")),
                c("REGEX 대체와 양끝 앵커(^a|b$), ax",
                        () -> b().field("code", "코드").rule(S2RuleType.REGEX, "^a|b$").build(),
                        F.text("code", "ax")),

                // ── 숫자 ──
                c("MIN_VALUE 19, 폼 문자열 '25'",
                        () -> b().field("age", "나이").rule(S2RuleType.MIN_VALUE, 19).build(),
                        F.text("age", "25")),
                c("MIN_VALUE 19, '25abc'",
                        () -> b().field("age", "나이").rule(S2RuleType.MIN_VALUE, 19).build(),
                        F.text("age", "25abc")),
                c("MAX_VALUE 100, '1,000'",
                        () -> b().field("qty", "수량").rule(S2RuleType.MAX_VALUE, 100).build(),
                        F.text("qty", "1,000")),

                // ── 공백 ──
                c("MAX_LENGTH 3, 'abc '",
                        () -> b().field("code", "코드").rule(S2RuleType.MAX_LENGTH, 3).build(),
                        F.text("code", "abc ")),
                c("MIN_LENGTH 4, 'ab  '",
                        () -> b().field("code", "코드").rule(S2RuleType.MIN_LENGTH, 4).build(),
                        F.text("code", "ab  ")),
                c("REQUIRED, 공백만",
                        () -> b().field("name", "이름").rule(S2RuleType.REQUIRED).build(),
                        F.text("name", "   ")),

                // ── 체크박스 ──
                c("ASSERT_TRUE, 미체크",
                        () -> b().field("agree", "약관").rule(S2RuleType.ASSERT_TRUE).build(),
                        F.checkbox("agree", "true", false)),
                c("ASSERT_TRUE, 체크(on)",
                        () -> b().field("agree", "약관").rule(S2RuleType.ASSERT_TRUE).build(),
                        F.checkbox("agree", "on", true)),

                // ── 형식 ──
                c("EMAIL, abc",
                        () -> b().field("email", "이메일").rule(S2RuleType.EMAIL).build(),
                        F.text("email", "abc")),

                // ── 조건부 ──
                c("조건부 필수, type=VIP 이고 vipCode 없음",
                        () -> b().field("type", "유형").field("vipCode", "VIP 코드").when("type", "VIP").rule(S2RuleType.REQUIRED).build(),
                        F.text("type", "VIP"), F.text("vipCode", "")),
                c("조건부 필수, type=NORMAL 이고 vipCode 없음",
                        () -> b().field("type", "유형").field("vipCode", "VIP 코드").when("type", "VIP").rule(S2RuleType.REQUIRED).build(),
                        F.text("type", "NORMAL"), F.text("vipCode", "")),

                // ── 주민번호 (검증번호 검사는 규칙 JSON 의 value 로 전달) ──
                c("JUMIN 기본값, 검증번호 불일치 번호",
                        () -> b().field("rrn", "주민번호").rule(S2RuleType.JUMIN).build(),
                        F.text("rrn", "900101-1234560")),
                c("JUMIN(true), 검증번호 불일치 번호",
                        () -> b().field("rrn", "주민번호").rule(S2RuleType.JUMIN, true).build(),
                        F.text("rrn", "900101-1234560")),

                // ── 필드 간 비교 ──
                c("EQUALS_FIELD 불일치",
                        () -> b().field("pw", "비밀번호").field("pw2", "비밀번호 확인").rule(S2RuleType.REQUIRED).rule(S2RuleType.EQUALS_FIELD, "pw").build(),
                        F.text("pw", "Secret123!"), F.text("pw2", "Other123!")),
                c("EQUALS_FIELD 앞뒤 공백만 다름",
                        () -> b().field("pw", "비밀번호").field("pw2", "비밀번호 확인").rule(S2RuleType.REQUIRED).rule(S2RuleType.EQUALS_FIELD, "pw").build(),
                        F.text("pw", "Secret123!"), F.text("pw2", " Secret123! ")),
                c("DATE_AFTER 최상위, 종료 < 시작",
                        () -> b().field("start", "시작일").field("end", "종료일").rule(S2RuleType.DATE_AFTER, "start").build(),
                        F.text("start", "2024-01-05"), F.text("end", "2024-01-01")),
                c("DATE_AFTER 일시(datetime-local), 종료 < 시작",
                        () -> b().field("start", "시작").field("end", "종료").rule(S2RuleType.DATE_AFTER, "start").build(),
                        F.text("start", "2024-01-01T09:00"), F.text("end", "2024-01-01T08:00")),
                c("DATE_AFTER 일시(datetime-local), 종료 > 시작",
                        () -> b().field("start", "시작").field("end", "종료").rule(S2RuleType.DATE_AFTER, "start").build(),
                        F.text("start", "2024-01-01T09:00"), F.text("end", "2024-01-02T08:00")),
                c("DATE_AFTER 날짜로 볼 수 없는 값",
                        () -> b().field("start", "시작일").field("end", "종료일").rule(S2RuleType.DATE_AFTER, "start").build(),
                        F.text("start", "2024-01-05"), F.text("end", "abc")),

                // ── 와일드카드 행 ──
                c("행의 하위 객체(NESTED), 1행 우편번호 빈 값",
                        () -> b().field("items[].name", "품목명").rule(S2RuleType.REQUIRED)
                                .field("items[].address", "주소").rule(S2RuleType.NESTED, sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED).build())
                                .build(),
                        F.text("items[0].name", "A"), F.text("items[0].address.zip", ""),
                        F.text("items[1].name", "B"), F.text("items[1].address.zip", "12345")),
                c("행의 하위 객체에서 같은 이름의 비교 대상 — 자기 객체 먼저(행보다)",
                        () -> b().field("items[].start", "행 시작일")
                                .field("items[].period", "기간").rule(S2RuleType.NESTED, sub().field("start", "기간 시작일")
                                        .field("end", "기간 종료일").rule(S2RuleType.DATE_AFTER, "start").build())
                                .build(),
                        F.text("items[0].start", "2024-01-01"), F.text("items[0].period.start", "2024-03-01"),
                        F.text("items[0].period.end", "2024-02-01")),
                c("EACH 행의 하위 객체에서 같은 이름의 비교 대상 — 자기 객체 먼저(행보다)",
                        () -> b().field("items", "품목").rule(S2RuleType.EACH, sub().field("start", "행 시작일")
                                .field("period", "기간").rule(S2RuleType.NESTED, sub().field("start", "기간 시작일")
                                        .field("end", "기간 종료일").rule(S2RuleType.DATE_AFTER, "start").build())
                                .build()).build(),
                        F.text("items[0].start", "2024-01-01"), F.text("items[0].period.start", "2024-03-01"),
                        F.text("items[0].period.end", "2024-02-01")),
                c("EQUALS_FIELD 다중 선택, 순서만 다름 → 같음",
                        () -> b().field("a", "A").field("b", "B").rule(S2RuleType.EQUALS_FIELD, "a").build(),
                        F.checkbox("a", "x", true), F.checkbox("a", "y", true), F.checkbox("b", "y", true), F.checkbox("b", "x", true)),
                c("행 안 비교 대상이 비면 바깥(루트) 값으로",
                        () -> b().field("start", "전체 시작일").field("items[].start", "행 시작일")
                                .field("items[].end", "행 종료일").rule(S2RuleType.DATE_AFTER, "start").build(),
                        F.text("start", "2024-05-01"), F.text("items[0].start", ""), F.text("items[0].end", "2024-04-01")),
                c("행의 하위 목록(EACH), 1행 2번째 태그 빈 값",
                        () -> b().field("items[].tags", "태그").rule(S2RuleType.EACH, sub().field("v", "값").rule(S2RuleType.REQUIRED).build())
                                .build(),
                        F.text("items[0].tags[0].v", "x"), F.text("items[0].tags[1].v", ""),
                        F.text("items[1].tags[0].v", "y")),
                c("행 필수, 2행 중 1행 빈 값",
                        () -> b().field("items[].name", "품목명").rule(S2RuleType.REQUIRED).build(),
                        F.text("items[0].name", "A"), F.text("items[1].name", "")),
                c("행 날짜 비교(상대 표기), 1행 종료 < 시작",
                        () -> b().field("items[].start", "시작일").field("items[].end", "종료일").rule(S2RuleType.DATE_AFTER, "start").build(),
                        F.text("items[0].start", "2024-01-01"), F.text("items[0].end", "2024-01-03"),
                        F.text("items[1].start", "2024-02-05"), F.text("items[1].end", "2024-02-01")),
                c("행 날짜 비교(상대 표기), 같은 이름의 최상위 필드가 있어도 행 값과 비교",
                        () -> b().field("start", "전체 시작일").field("items[].start", "행 시작일")
                                .field("items[].end", "행 종료일").rule(S2RuleType.DATE_AFTER, "start").build(),
                        F.text("start", "2000-01-01"),
                        F.text("items[0].start", "2024-02-05"), F.text("items[0].end", "2024-02-01")),
                c("행 날짜 비교(와일드카드 표기), 1행 종료 < 시작",
                        () -> b().field("items[].start", "시작일").field("items[].end", "종료일").rule(S2RuleType.DATE_AFTER, "items[].start").build(),
                        F.text("items[0].start", "2024-02-05"), F.text("items[0].end", "2024-02-01")),

                // ── 점 경로(중첩 객체 필드) ──
                c("점 경로 필수, address.zip 빈 값",
                        () -> b().field("address.zip", "우편번호").rule(S2RuleType.REQUIRED).build(),
                        F.text("address.zip", "")),
                c("점 경로 조건부 필수, 조건 충족",
                        () -> b().field("address.country", "국가")
                                .field("address.zip", "우편번호").when("address.country", "KR").rule(S2RuleType.REQUIRED).build(),
                        F.text("address.country", "KR"), F.text("address.zip", "")),
                c("점 경로 조건부 필수, 조건 불충족",
                        () -> b().field("address.country", "국가")
                                .field("address.zip", "우편번호").when("address.country", "KR").rule(S2RuleType.REQUIRED).build(),
                        F.text("address.country", "US"), F.text("address.zip", "")),

                // ── NESTED ──
                c("NESTED 하위 필수 누락",
                        () -> b().field("address", "주소").rule(S2RuleType.NESTED, sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("address.zip", "")),
                c("NESTED 하위 정상",
                        () -> b().field("address", "주소").rule(S2RuleType.NESTED, sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("address.zip", "12345")),
                c("NESTED 하위 형제 비교(EQUALS_FIELD)",
                        () -> b().field("account", "계정").rule(S2RuleType.NESTED, sub().field("pw", "비밀번호")
                                .field("pw2", "비밀번호 확인").rule(S2RuleType.REQUIRED).rule(S2RuleType.EQUALS_FIELD, "pw").build()).build(),
                        F.text("account.pw", "a1"), F.text("account.pw2", "b2")),
                c("NESTED 하위에서 최상위 필드와 비교(DATE_AFTER)",
                        () -> b().field("globalStart", "전체 시작일")
                                .field("period", "기간").rule(S2RuleType.NESTED, sub().field("end", "종료일").rule(S2RuleType.DATE_AFTER, "globalStart").build()).build(),
                        F.text("globalStart", "2024-02-05"), F.text("period.end", "2024-02-01")),

                // ── EACH ──
                c("EACH 행 필수, 2행 중 1행 빈 값",
                        () -> b().field("items", "품목").rule(S2RuleType.EACH, sub().field("name", "품목명").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("items[0].name", "A"), F.text("items[1].name", "")),
                c("EACH 행 안 비교(DATE_AFTER)",
                        () -> b().field("items", "품목").rule(S2RuleType.EACH, sub().field("start", "시작일")
                                .field("end", "종료일").rule(S2RuleType.DATE_AFTER, "start").build()).build(),
                        F.text("items[0].start", "2024-01-01"), F.text("items[0].end", "2024-01-05"),
                        F.text("items[1].start", "2024-02-05"), F.text("items[1].end", "2024-02-01")),
                c("EACH 행에서 최상위 필드와 비교(DATE_AFTER)",
                        () -> b().field("globalStart", "전체 시작일")
                                .field("items", "품목").rule(S2RuleType.EACH, sub().field("end", "종료일").rule(S2RuleType.DATE_AFTER, "globalStart").build()).build(),
                        F.text("globalStart", "2024-02-05"), F.text("items[0].end", "2024-02-01")),

                // ── 중첩 조합 ──
                c("NESTED 안의 EACH",
                        () -> b().field("order", "주문").rule(S2RuleType.NESTED, sub()
                                .field("lines", "주문 행").rule(S2RuleType.EACH, sub().field("qty", "수량").rule(S2RuleType.MIN_VALUE, 1).build()).build()).build(),
                        F.text("order.lines[0].qty", "3"), F.text("order.lines[1].qty", "0")),
                c("EACH 안의 NESTED",
                        () -> b().field("items", "품목").rule(S2RuleType.EACH, sub()
                                .field("addr", "배송지").rule(S2RuleType.NESTED, sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED).build()).build()).build(),
                        F.text("items[0].addr.zip", "12345"), F.text("items[1].addr.zip", "")),

                // ── 와일드카드 ──
                c("와일드카드 하위 경로(items[].period.start)",
                        () -> b().field("items[].period.start", "시작일").rule(S2RuleType.REQUIRED).build(),
                        F.text("items[0].period.start", "2024-01-01"), F.text("items[1].period.start", "")),
                c("와일드카드 행 조건(items[].type)",
                        () -> b().field("items[].type", "유형")
                                .field("items[].code", "코드").when("items[].type", "X").rule(S2RuleType.REQUIRED).build(),
                        F.text("items[0].type", "X"), F.text("items[0].code", ""),
                        F.text("items[1].type", "Y"), F.text("items[1].code", "")),
                c("와일드카드 행에서 최상위 필드와 비교",
                        () -> b().field("globalStart", "전체 시작일")
                                .field("items[].end", "종료일").rule(S2RuleType.DATE_AFTER, "globalStart").build(),
                        F.text("globalStart", "2024-02-05"), F.text("items[0].end", "2024-02-01"), F.text("items[1].end", "2024-03-01")),
                c("와일드카드 행이 하나도 없음",
                        () -> b().field("items[].name", "품목명").rule(S2RuleType.REQUIRED).build()),
                c("기본형 배열(tags[])",
                        () -> b().field("tags[]", "태그").rule(S2RuleType.REQUIRED).build(),
                        F.text("tags[0]", "a"), F.text("tags[1]", "")),
                c("와일드카드 인덱스 빈칸(0, 2 행만 있음)",
                        () -> b().field("items[].name", "품목명").rule(S2RuleType.REQUIRED).build(),
                        F.text("items[0].name", "A"), F.text("items[2].name", "B")),
                c("와일드카드 안의 EACH(orders[].items)",
                        () -> b().field("orders[].items", "품목").rule(S2RuleType.EACH, sub()
                                .field("qty", "수량").rule(S2RuleType.MIN_VALUE, 1).build()).build(),
                        F.text("orders[0].items[0].qty", "1"), F.text("orders[0].items[1].qty", "0")),

                // ── 조건·중첩 조합 ──
                c("NESTED 안 형제 조건(when country=KR)",
                        () -> b().field("address", "주소").rule(S2RuleType.NESTED, sub().field("country", "국가")
                                .field("zip", "우편번호").when("country", "KR").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("address.country", "KR"), F.text("address.zip", "")),
                c("NESTED 안 형제 조건 불충족(country=US)",
                        () -> b().field("address", "주소").rule(S2RuleType.NESTED, sub().field("country", "국가")
                                .field("zip", "우편번호").when("country", "KR").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("address.country", "US"), F.text("address.zip", "")),
                c("EACH 행 안 형제 조건(when type=X)",
                        () -> b().field("items", "품목").rule(S2RuleType.EACH, sub().field("type", "유형")
                                .field("code", "코드").when("type", "X").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("items[0].type", "X"), F.text("items[0].code", ""),
                        F.text("items[1].type", "Y"), F.text("items[1].code", "")),
                c("NESTED 안 와일드카드 행에서 최상위 필드와 비교",
                        () -> b().field("globalStart", "전체 시작일")
                                .field("order", "주문").rule(S2RuleType.NESTED, sub()
                                        .field("lines[].end", "종료일").rule(S2RuleType.DATE_AFTER, "globalStart").build()).build(),
                        F.text("globalStart", "2024-02-05"), F.text("order.lines[0].end", "2024-02-01"), F.text("order.lines[1].end", "2024-03-01")),
                c("NESTED 대상 입력이 아예 없음",
                        () -> b().field("address", "주소").rule(S2RuleType.NESTED, sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("other", "x")),
                c("EACH 대상 행이 아예 없음",
                        () -> b().field("items", "품목").rule(S2RuleType.EACH, sub().field("name", "품목명").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("other", "x")),
                c("3단계 점 경로(a.b.c) 최대 길이",
                        () -> b().field("company.ceo.name", "대표자명").rule(S2RuleType.MAX_LENGTH, 3).build(),
                        F.text("company.ceo.name", "홍길동전")),
                c("행 안 EQUALS_FIELD 상대 표기",
                        () -> b().field("items[].pw", "비밀번호").field("items[].pw2", "비밀번호 확인").rule(S2RuleType.EQUALS_FIELD, "pw").build(),
                        F.text("items[0].pw", "a"), F.text("items[0].pw2", "a"), F.text("items[1].pw", "a"), F.text("items[1].pw2", "b")),
                c("EACH 행 숫자 규칙(쉼표·공백)",
                        () -> b().field("items", "품목").rule(S2RuleType.EACH, sub().field("qty", "수량").rule(S2RuleType.MAX_VALUE, 100).build()).build(),
                        F.text("items[0].qty", " 50 "), F.text("items[1].qty", "1,000")),

                c("NESTED 안 조건이 최상위 필드를 참조(when globalType=X)",
                        () -> b().field("globalType", "유형")
                                .field("address", "주소").rule(S2RuleType.NESTED, sub()
                                        .field("zip", "우편번호").when("globalType", "X").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("globalType", "X"), F.text("address.zip", "")),
                c("와일드카드 행 조건이 최상위 필드를 참조(when globalType=X)",
                        () -> b().field("globalType", "유형")
                                .field("items[].code", "코드").when("globalType", "X").rule(S2RuleType.REQUIRED).build(),
                        F.text("globalType", "X"), F.text("items[0].code", "")),
                c("EACH 행 조건이 최상위 필드를 참조(when globalType=X)",
                        () -> b().field("globalType", "유형")
                                .field("items", "품목").rule(S2RuleType.EACH, sub()
                                        .field("code", "코드").when("globalType", "X").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("globalType", "X"), F.text("items[0].code", "")),

                c("EACH 행 조건, 같은 이름의 최상위 필드보다 행 값 우선",
                        () -> b().field("type", "전체 유형")
                                .field("items", "품목").rule(S2RuleType.EACH, sub().field("type", "유형")
                                        .field("code", "코드").when("type", "X").rule(S2RuleType.REQUIRED).build()).build(),
                        F.text("type", "X"), F.text("items[0].type", "Y"), F.text("items[0].code", "")),
                c("빈 값 조건(when memo = null), memo 빈 문자열",
                        () -> b().field("memo", "메모")
                                .field("reason", "사유").when("memo", null).rule(S2RuleType.REQUIRED).build(),
                        F.text("memo", ""), F.text("reason", "")),

                // ── 체크박스 그룹 ──
                c("체크박스 그룹 필수, 하나도 선택 안 함",
                        () -> b().field("hobbies", "취미").rule(S2RuleType.REQUIRED).build(),
                        F.checkbox("hobbies", "a", false), F.checkbox("hobbies", "b", false), F.checkbox("hobbies", "c", false)),
                c("체크박스 그룹 필수, 하나 선택",
                        () -> b().field("hobbies", "취미").rule(S2RuleType.REQUIRED).build(),
                        F.checkbox("hobbies", "a", false), F.checkbox("hobbies", "b", true), F.checkbox("hobbies", "c", false)),

                // ── 조건 연산자: memo 는 조건이 충족될 때만 필수이므로 memo 오류 = 조건 충족 ──
                c("EQ, 체크박스 그룹 두 개 체크 중 하나와 같음 (배열 정규화)",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("hobbies", "a").build(),
                        F.text("memo", ""), F.checkbox("hobbies", "a", true), F.checkbox("hobbies", "b", true)),
                c("NE, 다른 값 → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("type", S2Operator.NE, "A").build(),
                        F.text("memo", ""), F.text("type", "B")),
                c("NE, 같은 값 → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("type", S2Operator.NE, "A").build(),
                        F.text("memo", ""), F.text("type", "A")),
                c("NE, 빈 값 → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("type", S2Operator.NE, "A").build(),
                        F.text("memo", ""), F.text("type", "")),
                c("GT 19, '20' → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.GT, 19).build(),
                        F.text("memo", ""), F.text("age", "20")),
                c("GT 19, '19' → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.GT, 19).build(),
                        F.text("memo", ""), F.text("age", "19")),
                c("GT 19, '1,000' → 숫자 아님, 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.GT, 19).build(),
                        F.text("memo", ""), F.text("age", "1,000")),
                c("GT 19, 빈 값 → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.GT, 19).build(),
                        F.text("memo", ""), F.text("age", "")),
                c("GTE 19, ' 19 ' → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.GTE, "19").build(),
                        F.text("memo", ""), F.text("age", " 19 ")),
                c("LT 19, '18.5' → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.LT, 19).build(),
                        F.text("memo", ""), F.text("age", "18.5")),
                c("LTE 19, '19.01' → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.LTE, 19).build(),
                        F.text("memo", ""), F.text("age", "19.01")),
                c("IN [A,B], 'B' → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("type", S2Operator.IN, List.of("A", "B")).build(),
                        F.text("memo", ""), F.text("type", "B")),
                c("IN [A,B], 'C' → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("type", S2Operator.IN, new String[] { "A", "B" }).build(),
                        F.text("memo", ""), F.text("type", "C")),
                c("IN [x,b], 체크박스 그룹에 b 포함 → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("hobbies", S2Operator.IN, List.of("x", "b")).build(),
                        F.text("memo", ""), F.checkbox("hobbies", "a", true), F.checkbox("hobbies", "b", true)),
                c("NOT_IN [A,B], 'C' → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("type", S2Operator.NOT_IN, List.of("A", "B")).build(),
                        F.text("memo", ""), F.text("type", "C")),
                c("NOT_IN [A,B], 'A' → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("type", S2Operator.NOT_IN, List.of("A", "B")).build(),
                        F.text("memo", ""), F.text("type", "A")),
                c("EMPTY, 빈 값 → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("email", S2Operator.EMPTY).build(),
                        F.text("memo", ""), F.text("email", "  ")),
                c("EMPTY, 값 있음 → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("email", S2Operator.EMPTY).build(),
                        F.text("memo", ""), F.text("email", "a@b.com")),
                c("NOT_EMPTY, 체크 안 한 그룹 → 불충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("hobbies", S2Operator.NOT_EMPTY).build(),
                        F.text("memo", ""), F.checkbox("hobbies", "a", false), F.checkbox("hobbies", "b", false)),
                c("NOT_EMPTY, 하나 체크한 그룹 → 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("hobbies", S2Operator.NOT_EMPTY).build(),
                        F.text("memo", ""), F.checkbox("hobbies", "a", false), F.checkbox("hobbies", "b", true)),
                c("when(field, null) 는 여전히 빈 값 조건",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED).when("email", null).build(),
                        F.text("memo", ""), F.text("email", "")),
                c("IN + and(GTE), 둘 다 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED)
                                .when("type", S2Operator.IN, List.of("A", "B")).and("age", S2Operator.GTE, 20).build(),
                        F.text("memo", ""), F.text("type", "A"), F.text("age", "20")),
                c("IN + and(GTE), 하나만 충족",
                        () -> b().field("memo", "메모").rule(S2RuleType.REQUIRED)
                                .when("type", S2Operator.IN, List.of("A", "B")).and("age", S2Operator.GTE, 20).build(),
                        F.text("memo", ""), F.text("type", "A"), F.text("age", "19")),
                c("와일드카드 행, NE 조건",
                        () -> b().field("items[].qty", "수량").rule(S2RuleType.REQUIRED).when("items[].type", S2Operator.NE, "X").build(),
                        F.text("items[0].type", "X"), F.text("items[0].qty", ""),
                        F.text("items[1].type", "Y"), F.text("items[1].qty", "")),

                // ── 가입 폼 형태(정상 입력은 양쪽 모두 통과해야 함) ──
                c("가입 폼 정상 입력",
                        () -> b()
                                .field("name", "이름")
                                .field("password", "비밀번호").rule(S2RuleType.REQUIRED).rule(S2RuleType.PASSWORD)
                                .field("passwordCheck", "비밀번호 확인").rule(S2RuleType.REQUIRED).rule(S2RuleType.EQUALS_FIELD, "password")
                                .field("privacy1Agreed", "이용약관").rule(S2RuleType.REQUIRED).rule(S2RuleType.ASSERT_TRUE)
                                .build(),
                        F.text("name", "홍길동"), F.text("password", "Passw0rd!"), F.text("passwordCheck", "Passw0rd!"),
                        F.checkbox("privacy1Agreed", "true", true)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void serverAndClientReportTheSameInvalidFields(String description, Supplier<S2Validator<Map<String, Object>>> validatorFactory,
            List<F> fields) {
        S2Validator<Map<String, Object>> validator = validatorFactory.get();

        Set<String> serverInvalid = new TreeSet<>();
        validator.validate(toServerTarget(fields), error -> serverInvalid.add(error.fieldName()), Locale.KOREAN);

        String rulesJson = validator.getRulesJson(Locale.KOREAN);
        Set<String> clientInvalid = clientInvalidFields(rulesJson, fields);

        Assertions.assertEquals(serverInvalid, clientInvalid,
                "[폼 경로 판정 불일치] " + description + " — 규칙 JSON: " + rulesJson);
    }

    /**
     * The form-free {@code S2Validator.check(rules, data)} judges the same data the server validates (nested maps and
     * lists, as Spring binds them) exactly like the server.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void serverAndFormFreeCheckReportTheSameInvalidFields(String description,
            Supplier<S2Validator<Map<String, Object>>> validatorFactory, List<F> fields) {
        S2Validator<Map<String, Object>> validator = validatorFactory.get();
        Map<String, Object> target = toServerTarget(fields);

        Set<String> serverInvalid = new TreeSet<>();
        validator.validate(target, error -> serverInvalid.add(error.fieldName()), Locale.KOREAN);

        String rulesJson = validator.getRulesJson(Locale.KOREAN);
        String dataJson = io.github.devers2.s2util.json.S2JsonUtil.toJson(target);
        Value errors = jsContext.eval("js", "(r, d) => __S2Validator.check(r, JSON.parse(d))").execute(rulesJson, dataJson);
        Assertions.assertFalse(errors.hasMember("__system_error__"), "JS 시스템 오류: " + errors);

        Assertions.assertEquals(serverInvalid, new TreeSet<>(errors.getMemberKeys()),
                "[check() 판정 불일치] " + description + " — 데이터: " + dataJson);
    }

    @Test
    void wildcardRowsValidateNestedAndEachOnBothSides() {
        // 판정 일치만으로는 못 잡는다(예전에는 두 쪽 모두 건너뛰어 '같은' 결과) — 기대 오류를 직접 확인
        S2Validator<Map<String, Object>> validator = b()
                .field("items[].address", "주소").rule(S2RuleType.NESTED, sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED).build())
                .field("items[].tags", "태그").rule(S2RuleType.EACH, sub().field("v", "값").rule(S2RuleType.REQUIRED).build())
                .build();
        List<F> fields = List.of(F.text("items[0].address.zip", ""), F.text("items[0].tags[0].v", "x"),
                F.text("items[0].tags[1].v", ""), F.text("items[1].address.zip", "12345"));
        Set<String> expected = new TreeSet<>(List.of("items[0].address.zip", "items[0].tags[1].v"));
        Set<String> server = new TreeSet<>(validator.validateAll(toServerTarget(fields), Locale.KOREAN).toMap().keySet());
        Assertions.assertEquals(expected, server);
        Assertions.assertEquals(expected, clientInvalidFields(validator.getRulesJson(Locale.KOREAN), fields));
    }

    @Test
    void errorsComeInDeclarationOrderOnBothSides() {
        // 와일드카드 그룹을 일반 필드보다 먼저 처리해 오류 순서가 선언 순서와 달랐다 — 이제 두 쪽 모두 선언 순서
        S2Validator<Map<String, Object>> validator = b().field("title", "제목").rule(S2RuleType.REQUIRED)
                .field("items[].name", "품목명").rule(S2RuleType.REQUIRED)
                .field("memo", "메모").rule(S2RuleType.REQUIRED)
                .build();
        List<F> fields = List.of(F.text("title", ""), F.text("items[0].name", ""), F.text("memo", ""));
        List<String> expected = List.of("title", "items[0].name", "memo");
        Assertions.assertEquals(expected, List.copyOf(validator.validateAll(toServerTarget(fields), Locale.KOREAN).toMap().keySet()));
        Value form = jsContext.getBindings("js").getMember("__makeForm").execute(toFieldsJson(fields));
        Value errors = jsContext.getBindings("js").getMember("__S2Validator").invokeMember("validate", form,
                validator.getRulesJson(Locale.KOREAN));
        Assertions.assertEquals(expected, List.copyOf(errors.getMemberKeys()));
    }

    @Test
    @DisplayName("빈 배열(아무것도 고르지 않은 다중 선택)은 서버·check() 모두 빈 값으로 보고 필수 외 규칙을 건너뛴다")
    void emptyArrayIsEmptyValueOnBothSides() {
        S2Validator<Map<String, Object>> validator = b()
                .field("tags", "태그").rule(S2RuleType.REGEX, "[a-z]+")
                .field("qty", "수량").rule(S2RuleType.MIN_VALUE, 1)
                .field("codes", "코드").rule(S2RuleType.REQUIRED)
                .build();
        String dataJson = "{\"tags\":[],\"qty\":[],\"codes\":[]}";
        Map<String, Object> target = io.github.devers2.s2util.json.S2JsonUtil.parseObject(dataJson);

        Set<String> serverInvalid = new TreeSet<>();
        validator.validate(target, error -> serverInvalid.add(error.fieldName()), Locale.KOREAN);
        Value errors = jsContext.eval("js", "(r, d) => __S2Validator.check(r, JSON.parse(d))")
                .execute(validator.getRulesJson(Locale.KOREAN), dataJson);

        Assertions.assertEquals(Set.of("codes"), serverInvalid, "서버: 빈 배열은 REQUIRED 만 실패");
        Assertions.assertEquals(serverInvalid, new TreeSet<>(errors.getMemberKeys()), "check() 판정 불일치");
    }

    /** {"address":{}} 처럼 빈 객체로 온 값도 객체다. 이전에는 서버가 Map 으로 받으면 안쪽 규칙을 건너뛰어 필수 값이 빠져도 통과했다. */
    @Test
    @DisplayName("NESTED 는 빈 객체의 안쪽도 검증한다(서버 Map·DTO·check() 같음). 없거나 null·빈 글자·빈 목록이면 건너뛴다")
    void nestedRulesRunInsideAnEmptyObject() {
        S2Validator<Object> address = sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED)
                .field("city", "도시").rule(S2RuleType.MAX_LENGTH, 10).build();
        S2Validator<Map<String, Object>> validator = b().field("address", "주소").rule(S2RuleType.NESTED, address)
                .field("items[].address", "행 주소").rule(S2RuleType.NESTED, address)
                .field("rows", "행").rule(S2RuleType.EACH, sub().field("address", "주소").rule(S2RuleType.NESTED, address).build())
                .build();
        assertInvalid(Set.of("address.zip", "items[0].address.zip", "rows[1].address.zip"), validator,
                "{\"address\":{},\"items\":[{\"address\":{}},{\"address\":null}],\"rows\":[{\"n\":1},{\"address\":{}}]}");
        assertInvalid(Set.of(), validator, "{}");
        assertInvalid(Set.of(), validator, "{\"address\":null}");
        for (Object none : List.of("", List.of())) {
            Assertions.assertTrue(validator.validateAll(new HashMap<>(Map.of("address", none)), Locale.KOREAN).isValid(), "서버: " + none);
        }

        // 빈 객체라도 값이 없는 것이라 REQUIRED·람다는 지금과 같다
        S2Validator<Map<String, Object>> required = b().field("address", "주소").rule(S2RuleType.REQUIRED).rule((Object v) -> v != null).build();
        Map<String, Object> target = io.github.devers2.s2util.json.S2JsonUtil.parseObject("{\"address\":{}}");
        Assertions.assertEquals(1, required.validateAll(target, Locale.KOREAN).getErrors().size());

        // Optional 에 든 빈 객체, DTO 의 빈 객체
        Assertions.assertEquals(Set.of("address.zip"),
                validator.validateAll(new HashMap<>(Map.of("address", java.util.Optional.of(Map.of()))), Locale.KOREAN).toMap().keySet());
        S2Validator<Object> forDto = sub().field("address", "주소").rule(S2RuleType.NESTED, address).build();
        Assertions.assertEquals(Set.of("address.zip"),
                forDto.validateAll(new Order(new Address(null, null)), Locale.KOREAN).toMap().keySet());
    }

    record Address(String zip, String city) {}

    record Order(Address address) {}

    /**
     * 필드, 비교 대상, start 가 있는 자리(하위·행·루트 순서로 L: 종료보다 늦음, E: 이름, -: 없음), 거부되는지.
     * 가장 가까운 start 하나만 비교한다.
     */
    static Stream<Arguments> comparedRows() {
        List<Arguments> cases = new ArrayList<>();
        for (String end : List.of("items[].end", "items[0].end")) {
            for (String each : List.of("--- false", "--L true", "-L- true", "-EL false", "LE- false", "L-- false", "E-L true")) {
                cases.add(Arguments.of(end, "start", each.substring(0, 3), each.endsWith("true")));
            }
            for (String each : List.of("--- false", "--L false", "-L- true", "-EL false", "L-- false", "EL- true")) {
                cases.add(Arguments.of(end, "items[].start", each.substring(0, 3), each.endsWith("true")));
            }
        }
        for (String end : List.of("items[].subs[0].end", "items[0].subs[0].end")) {
            for (String each : List.of("--- false", "--L true", "-L- true", "-EL false", "L-- true", "ELL false", "E-L false", "LEE true")) {
                cases.add(Arguments.of(end, "start", each.substring(0, 3), each.endsWith("true")));
            }
        }
        return cases.stream();
    }

    record Sub(String start, String end) {}

    record Item(String start, String end, List<Sub> subs) {}

    record Body(String start, String end, List<Item> items) {}

    /** 번호를 적은 이름의 비교 대상도 와일드카드 행과 같이 가까운 행부터 찾는다. 이전에는 서버만 루트의 start 와 비교했다. */
    @ParameterizedTest(name = "{0} ↔ {1}: {2}")
    @MethodSource("comparedRows")
    @DisplayName("필드 간 비교 대상은 가까운 행부터 바깥으로 찾는다(DTO·Map·펼친 키·check() 같음)")
    void comparisonLooksInTheNearestRowFirst(String end, String target, String where, boolean rejected) {
        String[] starts = where.chars().mapToObj(c -> c == 'L' ? "2026-02-01" : c == 'E' ? "2026-01-01" : null).toArray(String[]::new);
        Body dto = new Body(starts[2], "2026-01-15", List.of(new Item(starts[1], "2026-01-15", List.of(new Sub(starts[0], "2026-01-15")))));
        Map<String, Object> flat = new HashMap<>();
        String[] owners = { "items[0].subs[0].", "items[0].", "" };
        for (int i = 0; i < owners.length; i++) {
            flat.put(owners[i] + "end", "2026-01-15");
            flat.put(owners[i] + "start", starts[i]);
        }
        Set<String> expected = rejected ? Set.of(end.replace("[]", "[0]")) : Set.of();

        Assertions.assertEquals(expected, sub().field(end, "종료").rule(S2RuleType.DATE_AFTER, target).build()
                .validateAll(dto, Locale.KOREAN).toMap().keySet(), "DTO");
        S2Validator<Map<String, Object>> validator = b().field(end, "종료").rule(S2RuleType.DATE_AFTER, target).build();
        assertInvalid(expected, validator, io.github.devers2.s2util.json.S2JsonUtil.toJson(dto));
        assertInvalid(expected, validator, io.github.devers2.s2util.json.S2JsonUtil.toJson(flat));
    }

    /** items[].start 는 안쪽 번호(subs[0])가 아니라 items 의 행 번호를 따른다. 이전에는 브라우저가 items[0] 과 비교했다. */
    @Test
    @DisplayName("items[].start 로 적은 비교 대상은 그 컬렉션의 같은 행에서 찾는다")
    void comparisonWithTheSameRowOfTheNamedCollection() {
        String rows = "\"items\":[{\"start\":\"2026-02-01\",\"subs\":[{\"end\":\"2026-01-15\"}]},"
                + "{\"start\":\"2026-01-01\",\"subs\":[{\"end\":\"2026-01-15\"}]},{\"subs\":[{\"start\":\"2026-02-01\",\"end\":\"2026-01-15\"}]}]";
        S2FieldStep.BuilderStartStep<Object> sub = sub();
        S2Validator<Object> order = sub.field("items[].subs[0].end", "종료").rule(S2RuleType.DATE_AFTER, "items[].start").build();
        assertInvalid(Set.of("items[0].subs[0].end"), b().field("items[].subs[0].end", "종료")
                .rule(S2RuleType.DATE_AFTER, "items[].start").build(), "{" + rows + "}");
        assertInvalid(Set.of("order.items[0].subs[0].end"), b().field("order", "주문").rule(S2RuleType.NESTED, order).build(),
                "{\"order\":{" + rows + "},\"items\":[{\"start\":\"2026-01-01\"},{\"start\":\"2026-02-01\"}]}");
    }

    /** 이전에는 행에서 먼저 찾은 것이 자기 자신이라 서버·브라우저 모두 늘 통과했다(번호를 적은 이름은 브라우저만). */
    @Test
    @DisplayName("이름이 같은 바깥 필드와 비교하면 자기 자신은 건너뛴다")
    void comparisonSkipsTheFieldItself() {
        String late = "{\"start\":\"2026-02-01\",\"items\":[{\"start\":\"2026-01-15\"},{\"start\":\"2026-02-01\"}]}";
        String none = "{\"items\":[{\"start\":\"2026-01-15\"}]}";
        for (S2RuleType type : List.of(S2RuleType.DATE_AFTER, S2RuleType.EQUALS_FIELD)) {
            S2Validator<Object> row = sub().field("start", "행 시작").rule(type, "start").build();
            S2Validator<Map<String, Object>> each = b().field("items", "행").rule(S2RuleType.EACH, row)
                    .field("start", "전체 시작").rule(S2RuleType.DATE).build();
            S2Validator<Map<String, Object>> nested = b().field("items[]", "행").rule(S2RuleType.NESTED, row)
                    .field("start", "전체 시작").rule(S2RuleType.DATE).build();
            for (S2Validator<Map<String, Object>> validator : List.of(each, nested, sameName("items[].start", type), sameName("items[0].start", type))) {
                assertInvalid(Set.of("items[0].start"), validator, late);
                // 바깥에 값이 없으면 다른 비교 대상이 없을 때와 같다
                assertInvalid(type == S2RuleType.DATE_AFTER ? Set.of() : Set.of("items[0].start"), validator, none);
                String message = validator.validateAll(io.github.devers2.s2util.json.S2JsonUtil.parseObject(late), Locale.KOREAN)
                        .getErrors().get(0).defaultMessage();
                Assertions.assertTrue(message.contains("전체 시작"), message);
                Assertions.assertTrue(validator.getRulesJson(Locale.KOREAN).contains(message), message);
            }
        }
        // 경로를 다 적어 자기 자신을 가리키면 그대로 둔다: 모든 행이 첫 행과 같은지 볼 때 첫 행은 자신과 비교한다
        String rows = "{\"items\":[{\"start\":\"a\",\"sub\":{\"start\":\"a\"}},{\"start\":\"a\"},{\"start\":\"b\"}]}";
        for (String field : List.of("items[].start", "items[0].start")) {
            assertInvalid(field.contains("[]") ? Set.of("items[2].start") : Set.of(),
                    b().field(field, "행 시작").rule(S2RuleType.EQUALS_FIELD, "items[0].start").build(), rows);
        }
        S2Validator<Object> inner = sub().field("start", "시작").rule(S2RuleType.EQUALS_FIELD, "sub.start").build();
        assertInvalid(Set.of(), b().field("order", "주문").rule(S2RuleType.NESTED, sub().field("sub", "하위").rule(S2RuleType.NESTED, inner).build()).build(),
                "{\"order\":{\"sub\":{\"start\":\"a\"}}}");
        assertInvalid(Set.of(), b().field("start", "시작").rule(S2RuleType.EQUALS_FIELD, "start").build(), "{\"start\":\"a\"}");
        // 안팎의 목록 이름이 같아도 rows[].start 는 바깥 행의 것이다
        assertInvalid(Set.of("rows[0].rows[0].end"), b().field("rows[].rows[0].end", "종료").rule(S2RuleType.DATE_AFTER, "rows[].start").build(),
                "{\"rows\":[{\"start\":\"2026-02-01\",\"rows\":[{\"start\":\"2026-01-01\",\"end\":\"2026-01-15\"}]},"
                        + "{\"start\":\"2026-01-01\",\"rows\":[{\"start\":\"2026-02-01\",\"end\":\"2026-01-15\"}]}]}");
        // 안쪽 행의 같은 이름은 바깥 행의 것과 비교한다
        assertInvalid(Set.of("items[0].subs[0].start"), sameName("items[].subs[0].start", S2RuleType.DATE_AFTER),
                "{\"start\":\"2026-01-01\",\"items\":[{\"start\":\"2026-02-01\",\"subs\":[{\"start\":\"2026-01-15\"}]}]}");
    }

    /** 이전에는 이름의 중간 객체(order.items 의 order)를 브라우저만 바깥 객체로 보아, 서버는 조건부 규칙을 건너뛰거나 비교하지 않았다. */
    @Test
    @DisplayName("하위 검증기는 이름의 중간 객체도 바깥 객체로 본다: order.items, items[0].period")
    void subValidatorSeesTheObjectsInsideItsName() {
        S2Validator<Object> row = sub().field("end", "종료").rule(S2RuleType.DATE_AFTER, "start")
                .field("memo", "메모").when("type", "A").rule(S2RuleType.REQUIRED).build();
        S2Validator<Map<String, Object>> each = b().field("order.items", "품목").rule(S2RuleType.EACH, row).build();
        String order = "{\"type\":\"%s\",\"start\":\"%s\",\"items\":[{\"end\":\"2026-01-15\"},{\"end\":\"2026-01-15\",\"start\":\"2026-01-01\",\"type\":\"B\"}]}";
        assertInvalid(Set.of("order.items[0].end", "order.items[0].memo"), each, "{\"order\":" + order.formatted("A", "2026-02-01") + "}");
        assertInvalid(Set.of(), each, "{\"type\":\"A\",\"start\":\"2026-02-01\",\"order\":" + order.formatted("B", "2026-01-01") + "}");
        assertInvalid(Set.of("order.items[0].end", "order.items[0].memo"), each,
                "{\"type\":\"A\",\"start\":\"2026-02-01\",\"order\":{\"items\":[{\"end\":\"2026-01-15\"}]}}");
        assertInvalid(Set.of("order.items[0].end", "order.items[0].memo"), each,
                "{\"order.type\":\"A\",\"order.start\":\"2026-02-01\",\"order.items[0].end\":\"2026-01-15\"}");

        for (String name : List.of("items[0].period", "items[].period")) {
            S2Validator<Map<String, Object>> nested = b().field(name, "기간").rule(S2RuleType.NESTED, row).build();
            assertInvalid(Set.of("items[0].period.end", "items[0].period.memo"), nested,
                    "{\"items\":[{\"type\":\"A\",\"start\":\"2026-02-01\",\"period\":{\"end\":\"2026-01-15\"}}]}");
        }
        // 와일드카드 행이면 그 앞의 객체·행까지: order.items[].period 의 order, orders[0].items[] 의 orders[0]
        String rows = "{\"%s\":%s{\"type\":\"A\",\"start\":\"2026-02-01\",\"items\":[{\"end\":\"2026-01-15\",\"period\":{\"end\":\"2026-01-15\"}}]}%s}";
        for (String owner : List.of("order", "orders[0]")) {
            String data = owner.equals("order") ? rows.formatted("order", "", "") : rows.formatted("orders", "[", "]");
            for (String name : List.of(".items[]", ".items[].period")) {
                String at = owner + name.replace("[]", "[0]");
                assertInvalid(Set.of(at + ".end", at + ".memo"), b().field(owner + name, "행").rule(S2RuleType.NESTED, row).build(), data);
            }
        }
    }

    /** 이전에는 바깥 필드를 items[].start·order.start 로 선언하면 라벨 대신 적은 이름(start)이 나왔다. */
    @Test
    @DisplayName("하위 검증기의 비교 문구는 items[].start·order.start 로 선언한 바깥 필드의 라벨을 쓴다")
    void subValidatorMessagesUseLabelsOfPathsInTheOuterValidator() {
        S2Validator<Object> end = sub().field("end", "종료").rule(S2RuleType.DATE_AFTER, "start").build();
        String row = "{\"start\":\"2026-02-01\",\"end\":\"2026-01-15\",\"period\":{\"end\":\"2026-01-15\"}}";
        String items = "{\"items\":[" + row + "]}";
        assertLabel("행 시작", b().field("items[].start", "행 시작").rule(S2RuleType.DATE).field("items", "품목").rule(S2RuleType.EACH, end).build(), items);
        for (String name : List.of("items[].period", "items[0].period")) {
            assertLabel("행 시작", b().field("items[].start", "행 시작").rule(S2RuleType.DATE).field(name, "기간").rule(S2RuleType.NESTED, end).build(), items);
        }
        String order = "{\"order\":{\"start\":\"2026-02-01\",\"items\":[{\"end\":\"2026-01-15\"}]}}";
        assertLabel("주문 시작", b().field("order.start", "주문 시작").rule(S2RuleType.DATE).field("order.items", "품목").rule(S2RuleType.EACH, end).build(), order);
        // 두 단계 안에서도: orders[] 의 items[] → 바깥 검증기의 orders[].start
        S2Validator<Object> middle = sub().field("items", "품목").rule(S2RuleType.EACH, end).build();
        assertLabel("주문 시작", b().field("orders[].start", "주문 시작").rule(S2RuleType.DATE).field("orders", "주문").rule(S2RuleType.EACH, middle).build(),
                "{\"orders\":[{\"start\":\"2026-02-01\",\"items\":[{\"end\":\"2026-01-15\"}]}]}");
        // 이름이 같으면 행 자신이 아니라 바깥 필드의 라벨이다
        S2Validator<Object> start = sub().field("start", "행 시작").rule(S2RuleType.DATE_AFTER, "start").build();
        assertLabel("전체 시작", b().field("start", "전체 시작").rule(S2RuleType.DATE).field("items[].start", "품목 시작").rule(S2RuleType.DATE)
                .field("items", "품목").rule(S2RuleType.EACH, start).build(), "{\"start\":\"2026-03-01\",\"items\":[{\"start\":\"2026-02-01\"}]}");
    }

    private static void assertLabel(String label, S2Validator<Map<String, Object>> validator, String data) {
        String message = validator.validateAll(io.github.devers2.s2util.json.S2JsonUtil.parseObject(data), Locale.KOREAN)
                .getErrors().get(0).defaultMessage();
        Assertions.assertTrue(message.contains(label), message);
        Assertions.assertTrue(validator.getRulesJson(Locale.KOREAN).contains(message), message);
    }

    /** 이전에는 이름 앞부분에 번호로 적은 행(items[0])을 서버가 건너뛰고, items[].start 를 안쪽 행의 start 로 읽었다. */
    @Test
    @DisplayName("번호를 적은 행 안의 와일드카드(items[0].subs[].end)도 안쪽 행부터 바깥 행으로 찾는다")
    void wildcardInsideANumberedRowSeesThatRow() {
        String data = "{\"start\":\"2026-01-01\",\"items\":[{\"start\":\"2026-02-01\",\"subs\":[{\"end\":\"2026-01-15\"%s}]}]}";
        for (String target : List.of("start", "items[].start", "items[0].start")) {
            assertInvalid(Set.of("items[0].subs[0].end"), wildcardEnd(target), data.formatted(""));
        }
        // 안쪽 행에도 start 가 있으면 짧은 이름만 안쪽 행의 것이다
        String inner = data.formatted(",\"start\":\"2026-01-10\"");
        assertInvalid(Set.of(), wildcardEnd("start"), inner);
        assertInvalid(Set.of(), wildcardEnd("items[0].subs[].start"), inner);
        assertInvalid(Set.of("items[0].subs[0].end"), wildcardEnd("items[].start"), inner);
        // 이름이 같으면 자기 자신이 아니라 바깥 행의 것이다
        assertInvalid(Set.of("items[0].subs[0].start"), sameName("items[0].subs[].start", S2RuleType.DATE_AFTER), inner);
        // 바깥 행의 값이 비면 최상위의 것이다
        assertInvalid(Set.of("items[0].subs[0].end"), wildcardEnd("start"),
                "{\"start\":\"2026-02-01\",\"items\":[{\"start\":\"\",\"subs\":[{\"end\":\"2026-01-15\"}]}]}");

        // 행이 값 하나인 목록도 같다
        assertInvalid(Set.of("items[0].days[0]"), b().field("items[0].days[]", "날짜").rule(S2RuleType.DATE_AFTER, "start").build(),
                "{\"items\":[{\"start\":\"2026-02-01\",\"days\":[\"2026-01-15\",\"2026-02-03\"]}]}");

        S2Validator<Map<String, Object>> labeled = b().field("items[0].start", "품목 시작").rule(S2RuleType.DATE)
                .field("items[0].subs[].end", "종료").rule(S2RuleType.DATE_AFTER, "start").field("start", "전체 시작").rule(S2RuleType.DATE).build();
        String message = labeled.validateAll(io.github.devers2.s2util.json.S2JsonUtil.parseObject(data.formatted("")), Locale.KOREAN)
                .getErrors().get(0).defaultMessage();
        Assertions.assertTrue(message.contains("품목 시작"), message);
        Assertions.assertTrue(labeled.getRulesJson(Locale.KOREAN).contains(message), message);
    }

    private static S2Validator<Map<String, Object>> wildcardEnd(String target) {
        return b().field("items[0].subs[].end", "종료").rule(S2RuleType.DATE_AFTER, target).build();
    }

    private static S2Validator<Map<String, Object>> sameName(String field, S2RuleType type) {
        return b().field(field, "행 시작").rule(type, "start").field("start", "전체 시작").rule(S2RuleType.DATE).build();
    }

    @Test
    @DisplayName("번호를 적은 이름의 메시지는 그 행의 라벨을 쓰고, 하위 검증기 안에서도 가까운 행부터 찾는다")
    void numberedNameUsesTheLabelOfItsRow() {
        S2Validator<Map<String, Object>> labels = b().field("start", "행사 시작").rule(S2RuleType.DATE)
                .field("items[0].start", "1부 시작").rule(S2RuleType.DATE)
                .field("items[0].end", "1부 종료").rule(S2RuleType.DATE_AFTER, "start").build();
        Map<String, Object> target = io.github.devers2.s2util.json.S2JsonUtil
                .parseObject("{\"start\":\"2026-01-01\",\"items\":[{\"start\":\"2026-02-01\",\"end\":\"2026-01-15\"}]}");
        String message = labels.validateAll(target, Locale.KOREAN).getErrors().get(0).defaultMessage();
        Assertions.assertTrue(message.contains("1부 시작"), message);
        Assertions.assertTrue(labels.getRulesJson(Locale.KOREAN).contains(message), message);

        S2Validator<Map<String, Object>> nested = b().field("order", "주문").rule(S2RuleType.NESTED,
                sub().field("items[0].code", "코드").rule(S2RuleType.EQUALS_FIELD, "code").build()).build();
        assertInvalid(Set.of("order.items[0].code"), nested, "{\"code\":\"z\",\"order\":{\"code\":\"y\",\"items\":[{\"code\":\"x\"}]}}");
        assertInvalid(Set.of(), nested, "{\"code\":\"z\",\"order\":{\"code\":\"y\",\"items\":[{\"code\":\"y\"}]}}");
        S2Validator<Map<String, Object>> confirm = b().field("order", "주문").rule(S2RuleType.NESTED,
                sub().field("items[0].confirm", "확인").rule(S2RuleType.EQUALS_FIELD, "code").build()).build();
        assertInvalid(Set.of(), confirm, "{\"code\":\"z\",\"order\":{\"code\":\"y\",\"items\":[{\"code\":\"x\",\"confirm\":\"x\"}]}}");
        assertInvalid(Set.of("order.items[0].confirm"), confirm, "{\"code\":\"z\",\"order\":{\"code\":\"y\",\"items\":[{\"confirm\":\"z\"}]}}");
        assertInvalid(Set.of(), confirm, "{\"code\":\"z\",\"order\":{\"items\":[{\"confirm\":\"z\"}]}}");
    }

    /** 빈 객체({})는 DTO·브라우저에서 값이 있는 것이다. 이전에는 본문을 Map 으로 받은 서버만 조건에서 빈 값으로 보았다. */
    @Test
    @DisplayName("조건은 빈 객체를 값이 있는 것으로 본다(서버 Map·DTO·check() 같음)")
    void conditionSeesAnEmptyObjectAsPresent() {
        S2Validator<Map<String, Object>> validator = b()
                .field("whenPresent").when("address", S2Operator.NOT_EMPTY).rule(S2RuleType.REQUIRED)
                .field("whenAbsent").when("address", S2Operator.EMPTY).rule(S2RuleType.REQUIRED)
                .field("whenSame").when("address", "Seoul").rule(S2RuleType.REQUIRED)
                .field("items[].memo").when("items[].address", S2Operator.NOT_EMPTY).rule(S2RuleType.REQUIRED)
                .field("items[].note").when("address", S2Operator.EMPTY).rule(S2RuleType.REQUIRED)
                .build();
        assertInvalid(Set.of("whenPresent", "items[0].memo"), validator, "{\"address\":{},\"items\":[{\"address\":{}},{\"n\":1}]}");
        assertInvalid(Set.of("whenAbsent", "items[0].memo", "items[1].note"), validator, "{\"items\":[{\"address\":{}},{\"n\":1}]}");
        for (String none : List.of("null", "\"\"", "[]")) {
            assertInvalid(Set.of("whenAbsent"), validator, "{\"address\":" + none + "}");
        }
        S2Validator<Object> forDto = sub().field("address.zip", "우편번호").when("address", S2Operator.NOT_EMPTY).rule(S2RuleType.REQUIRED).build();
        Assertions.assertEquals(Set.of("address.zip"),
                forDto.validateAll(new Order(new Address(null, null)), Locale.KOREAN).toMap().keySet());

        // DTO 의 Map 속성은 항목이 없으면 빈 값 그대로다(초깃값으로 둔 빈 Map 을 값이 온 것으로 보지 않는다)
        S2Validator<Object> options = sub().field("memo", "메모").when("options", S2Operator.NOT_EMPTY).rule(S2RuleType.REQUIRED).build();
        Assertions.assertTrue(options.validateAll(new Options(null, new HashMap<>()), Locale.KOREAN).isValid());
        Assertions.assertFalse(options.validateAll(new Options(null, Map.of("color", "red")), Locale.KOREAN).isValid());
    }

    record Options(String memo, Map<String, String> options) {}

    public record Row(Integer qty, Boolean picked, String memo, List<Row> subs) {}

    public record Cart(List<Row> items, List<String> tags, Address address, Map<String, Row> byCode, String reason, String note,
            String same, String other, String few) {}

    private static <T> S2Validator<T> conditionsOnTheListItself(S2FieldStep.BuilderStartStep<T> builder) {
        return builder
                .field("reason", "사유").when("items", S2Operator.EMPTY).rule(S2RuleType.REQUIRED)
                .field("note", "비고").when("items", S2Operator.NOT_EMPTY).and("address", S2Operator.NOT_EMPTY).rule(S2RuleType.REQUIRED)
                .field("same", "같음").when("tags", "A").rule(S2RuleType.REQUIRED)
                .field("other", "다름").when("tags", S2Operator.NOT_IN, List.of("A", "B")).rule(S2RuleType.REQUIRED)
                .field("few", "적음").when("byCode", S2Operator.EMPTY).rule(S2RuleType.REQUIRED)
                .field("items[].memo", "메모").when("items[].subs", S2Operator.NOT_EMPTY).rule(S2RuleType.REQUIRED)
                .build();
    }

    static Stream<Arguments> listsAndObjects() {
        Map<String, Row> codes = Map.of("A1", new Row(1, null, null, null));
        return Stream.of(
                Arguments.of("행·객체가 있다", new Cart(List.of(new Row(3, null, null, null)), List.of("A"), new Address("1", null), codes, null, null,
                        null, null, null), List.of(F.text("items[0].qty", "3"), F.text("tags[0]", "A"), F.text("address.zip", "1"),
                                F.text("byCode[A1].qty", "1")), Set.of("note", "same")),
                Arguments.of("빈 채로 보낸 행과 객체도 값이 있는 것이다", new Cart(List.of(new Row(null, null, null, null)), List.of("", "C"),
                        new Address("", null), codes, null, null, null, null, null), List.of(F.text("items[0].qty", ""), F.text("tags[0]", ""),
                                F.text("tags[1]", "C"), F.text("address.zip", ""), F.text("byCode[A1].qty", "")), Set.of("note", "other")),
                Arguments.of("아무것도 없다", new Cart(null, null, null, null, null, null, null, null, null), List.of(),
                        Set.of("reason", "other", "few")),
                Arguments.of("행 안의 목록", new Cart(List.of(new Row(1, null, null, List.of(new Row(2, null, null, null))), new Row(1, null, null, null)),
                        List.of("B"), null, codes, null, null, null, null, null), List.of(F.text("items[0].subs[0].qty", "2"), F.text("items[0].memo", ""),
                                F.text("items[1].qty", "1"), F.text("items[1].memo", ""), F.text("tags[0]", "B"), F.text("byCode[A1].qty", "1")),
                        Set.of("items[0].memo")));
    }

    /**
     * 이전에는 폼(items[0].qty 칸)과 펼친 키 Map 에서 목록·객체 자체의 조건을 늘 빈 값으로 보아, 품목이 있어도 "품목이 없으면 사유 필수"가 제출을
     * 막았다. DTO 로 받은 서버는 값이 있는 것으로 본다.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("listsAndObjects")
    @DisplayName("목록·객체 자체에 건 조건은 안쪽 이름이 있으면 값이 있는 것으로 본다(DTO·Map·펼친 키·check()·폼 같음)")
    void conditionsOnAListOrObjectLookAtTheNamesInsideIt(String when, Cart dto, List<F> inputs, Set<String> expected) {
        Assertions.assertEquals(expected, conditionsOnTheListItself(S2Validator.<Cart>builder()).validateAll(dto, Locale.KOREAN).toMap().keySet(), "DTO");
        S2Validator<Map<String, Object>> validator = conditionsOnTheListItself(b());
        assertInvalid(expected, validator, io.github.devers2.s2util.json.S2JsonUtil.toJson(dto));
        Map<String, Object> flat = new java.util.LinkedHashMap<>();
        inputs.forEach(f -> flat.put(f.name(), f.value()));
        assertInvalid(expected, validator, io.github.devers2.s2util.json.S2JsonUtil.toJson(flat));
        List<F> form = new ArrayList<>(inputs);
        List.of("reason", "note", "same", "other", "few").forEach(name -> form.add(F.text(name, "")));
        Assertions.assertEquals(expected, clientInvalidFields(validator.getRulesJson(Locale.KOREAN), form), "폼");
    }

    /** 체크하지 않은 체크박스는 이름도 전송되지 않는다. Spring 표시자({@code _items[0].picked})가 있으면 서버에 행이 생긴다. */
    @Test
    @DisplayName("목록 조건은 실제로 전송되는 칸만 본다: 체크하지 않은 체크박스뿐이면 목록이 없다")
    void conditionsOnAListIgnoreControlsThatAreNotSent() {
        String rules = b().field("reason", "사유").when("items", S2Operator.EMPTY).rule(S2RuleType.REQUIRED).build().getRulesJson(Locale.KOREAN);
        F reason = F.text("reason", "");
        Assertions.assertEquals(Set.of("reason"), clientInvalidFields(rules, List.of(reason, F.checkbox("items[0].picked", "true", false))));
        Assertions.assertEquals(Set.of(), clientInvalidFields(rules, List.of(reason, F.checkbox("items[0].picked", "true", true))));
        for (String marker : List.of("_items[0].picked", "!items[0].picked")) {
            Assertions.assertEquals(Set.of(), clientInvalidFields(rules, List.of(reason, F.checkbox("items[0].picked", "true", false),
                    new F(marker, "hidden", "on", false))), marker);
        }
        // 목록의 칸이 체크박스면 체크한 값이 목록에 든다
        String byTag = b().field("reason", "사유").when("tags", "A").rule(S2RuleType.REQUIRED).build().getRulesJson(Locale.KOREAN);
        for (boolean checked : new boolean[] { true, false }) {
            Assertions.assertEquals(checked ? Set.of("reason") : Set.of(), clientInvalidFields(byTag,
                    List.of(reason, F.checkbox("tags[0]", "A", checked), F.checkbox("tags[1]", "B", true))));
        }
    }

    /** 펼친 키의 {@code Map} 항목도 행이다. 이전에는 번호가 아니면 건너뛰어, DTO 에는 걸리는 규칙이 폼 파라미터 Map 에서는 경고 없이 통과했다. */
    @Test
    @DisplayName("펼친 키로 온 Map 의 항목도 필수·개수·행 규칙으로 판정한다(DTO·중첩 Map 과 같음)")
    void mapEntriesUnderFlatKeysAreRows() {
        S2Validator<Object> row = sub().field("memo", "메모").rule(S2RuleType.REQUIRED).build();
        S2Validator<Object> validator = sub()
                .field("byCode", "행").rule(S2RuleType.REQUIRED).rule(S2RuleType.MAX_SIZE, 1).rule(S2RuleType.EACH, row)
                .field("byCode[].qty", "수량").rule(S2RuleType.MAX_VALUE, 5)
                .field("grid", "표").rule(S2RuleType.REQUIRED)
                .build();
        Row wrong = new Row(8, null, null, null);
        Cart dto = new Cart(null, null, null, new java.util.TreeMap<>(Map.of("A1", new Row(1, null, "a", null), "m.h", wrong)), null, null, null, null, null);
        Map<String, Object> flat = Map.of("byCode[A1].qty", "1", "byCode[A1].memo", "a", "byCode[m.h].qty", "8", "byCode[m.h].memo", "", "grid[0][1]", "x");
        Set<String> expected = Set.of("byCode", "byCode[m.h].memo", "byCode[m.h].qty");
        Assertions.assertEquals(expected, validator.validateAll(flat, Locale.KOREAN).toMap().keySet());
        Set<String> forDto = new TreeSet<>(validator.validateAll(dto, Locale.KOREAN).toMap().keySet());
        Assertions.assertTrue(forDto.remove("grid")); // DTO 에는 없는 필드
        Assertions.assertEquals(expected, forDto);
    }

    /** 이름마다 모든 키를 다시 훑으면 행 수의 제곱으로 느려진다(이전에는 점이 든 목록의 하위 검증기가 4,000행에 2초). */
    @Test
    @DisplayName("키가 많은 펼친 Map 도 행 수에 비례하는 시간에 판정하고, 훑어볼 수 없는 Map 은 예외 없이 빈 값으로 본다")
    void manyFlatKeys() {
        Map<String, Object> flat = new java.util.LinkedHashMap<>();
        for (int i = 0; i < 6_000; i++) {
            flat.put("order.items[" + i + "].qty", "3");
            flat.put("order.items[" + i + "].address.zip", i % 2 == 0 ? "1" : "");
        }
        S2Validator<Map<String, Object>> validator = b()
                .field("order.items[].address", "주소").rule(S2RuleType.NESTED, sub().field("zip", "우편번호").rule(S2RuleType.REQUIRED).build())
                .field("order.items[].qty", "수량").when("order.items", S2Operator.NOT_EMPTY).and("order.others[].type", S2Operator.EMPTY)
                .rule(S2RuleType.MAX_VALUE, 2)
                .build();
        Assertions.assertEquals(9_000, Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(4),
                () -> validator.validateAll(flat, Locale.KOREAN).toMap().size()));

        Map<String, Object> keysOnly = new java.util.AbstractMap<>() {
            @Override
            public boolean containsKey(Object key) {
                return "a".equals(key);
            }

            @Override
            public Object get(Object key) {
                return "a".equals(key) ? "1" : null;
            }

            @Override
            public Set<Entry<String, Object>> entrySet() {
                throw new UnsupportedOperationException();
            }
        };
        Assertions.assertEquals(Set.of("b"), b().field("b", "나").when("items", S2Operator.EMPTY).and("a", "1").rule(S2RuleType.REQUIRED).build()
                .validateAll(keysOnly, Locale.KOREAN).toMap().keySet());
    }

    public record Codes(Map<String, Object> byCode, Map<String, Object> settings, String start) {}

    /** 이전에는 서버가 {@code byCode[A1].qty} 를 읽지 못해 필수는 늘 실패하고 나머지 규칙은 늘 통과했다. {@code check()} 도 중첩 데이터에서 같았다. */
    @Test
    @DisplayName("Map 의 키를 괄호로 적은 이름을 읽는다: 값·하위 검증기·조건·비교 대상(DTO·Map·펼친 키·check()·폼 같음)")
    void mapKeysInBrackets() {
        S2Validator<Object> row = sub().field("end", "종료").rule(S2RuleType.DATE_AFTER, "start").build();
        S2Validator<Map<String, Object>> validator = b()
                .field("byCode[A1].qty", "수량").rule(S2RuleType.REQUIRED).rule(S2RuleType.MAX_VALUE, 5)
                .field("byCode['B2'].qty", "수량").rule(S2RuleType.REQUIRED).rule(S2RuleType.MAX_VALUE, 5)
                .field("byCode[none].qty", "수량").rule(S2RuleType.MAX_VALUE, 5)
                .field("byCode[A1]", "행").rule(S2RuleType.NESTED, row)
                .field("settings[mail.host]", "서버").rule(S2RuleType.REQUIRED).rule(S2RuleType.MAX_LENGTH, 3)
                .field("byCode[A1].memo", "메모").when("byCode[A1].type", "X").rule(S2RuleType.REQUIRED)
                .field("byCode[B2].end", "종료").rule(S2RuleType.DATE_AFTER, "start")
                .field("byCode[C3].end", "종료").rule(S2RuleType.DATE_AFTER, "byCode[].start")
                .build();
        String data = "{\"byCode\":{\"A1\":{\"qty\":%s,\"type\":\"%s\",\"start\":\"2026-02-01\",\"end\":\"%s\",\"memo\":\"\"},"
                + "\"B2\":{\"qty\":%s,\"start\":\"2026-02-01\",\"end\":\"%s\"},\"C3\":{\"start\":\"2026-02-01\",\"end\":\"%s\"}},"
                + "\"settings\":{\"mail.host\":\"%s\"},\"start\":\"2026-01-01\"}";
        record Case(Set<String> expected, Object... values) {}
        for (Case c : List.of(
                new Case(Set.of(), 5, "Y", "2026-02-02", 1, "2026-02-01", "2026-03-01", "abc"),
                new Case(Set.of("byCode[A1].qty", "byCode[A1].end", "byCode[A1].memo", "byCode['B2'].qty", "byCode[B2].end", "byCode[C3].end",
                        "settings[mail.host]"), 8, "X", "2026-01-15", 9, "2026-01-15", "2026-01-15", "abcd"),
                new Case(Set.of("byCode[A1].qty", "byCode['B2'].qty", "settings[mail.host]"), "null", "Y", "2026-02-02", "\"\"", "2026-02-01",
                        "2026-03-01", ""))) {
            String json = data.formatted(c.values());
            assertInvalid(c.expected(), validator, json);
            Codes dto = io.github.devers2.s2util.json.S2JsonUtil.fromJson(json, Codes.class);
            Assertions.assertEquals(c.expected(), validatorOf(validator).validateAll(dto, Locale.KOREAN).toMap().keySet(), "DTO " + json);
            // 폼의 칸 이름과 펼친 키(폼 파라미터 Map)
            Map<String, Object> flat = new java.util.LinkedHashMap<>();
            List<F> form = new ArrayList<>();
            dto.byCode().forEach((code, value) -> ((Map<?, ?>) value).forEach((name, v) -> {
                String text = v == null ? "" : String.valueOf(v).replace(".0", "");
                flat.put("byCode[" + code + "]." + name, text);
                form.add(F.text("byCode[" + code + "]." + name, text));
            }));
            flat.put("byCode['B2'].qty", flat.get("byCode[B2].qty"));
            form.add(F.text("byCode['B2'].qty", String.valueOf(flat.get("byCode[B2].qty"))));
            flat.put("settings[mail.host]", dto.settings().get("mail.host"));
            form.add(F.text("settings[mail.host]", String.valueOf(dto.settings().get("mail.host"))));
            flat.put("start", dto.start());
            form.add(F.text("start", dto.start()));
            assertInvalid(c.expected(), validator, io.github.devers2.s2util.json.S2JsonUtil.toJson(flat));
            Assertions.assertEquals(c.expected(), clientInvalidFields(validator.getRulesJson(Locale.KOREAN), form), "폼 " + json);
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static S2Validator<Object> validatorOf(S2Validator<?> validator) {
        return (S2Validator) validator;
    }

    private static void assertInvalid(Set<String> expected, S2Validator<Map<String, Object>> validator, String dataJson) {
        Map<String, Object> target = io.github.devers2.s2util.json.S2JsonUtil.parseObject(dataJson);
        Assertions.assertEquals(expected, validator.validateAll(target, Locale.KOREAN).toMap().keySet(), "서버: " + dataJson);
        Value errors = jsContext.eval("js", "(r, d) => __S2Validator.check(r, JSON.parse(d))")
                .execute(validator.getRulesJson(Locale.KOREAN), dataJson);
        Assertions.assertEquals(expected, errors.getMemberKeys(), "check(): " + dataJson);
    }

    private static Set<String> clientInvalidFields(String rulesJson, List<F> fields) {
        Value form = jsContext.getBindings("js").getMember("__makeForm").execute(toFieldsJson(fields));
        Value errors = jsContext.getBindings("js").getMember("__S2Validator").invokeMember("validate", form, rulesJson);
        Assertions.assertFalse(errors.hasMember("__system_error__"), "JS 시스템 오류: " + errors);
        return new TreeSet<>(errors.getMemberKeys());
    }

    /**
     * Builds the server-side target as Spring binding would: unchecked checkboxes/radios are absent, a checkbox group
     * with several elements becomes a list of the checked values, and paths such as {@code a.b[0].c} or
     * {@code tags[1]} become nested maps and lists. Missing list positions (index gaps) are left {@code null}.
     */
    private static Map<String, Object> toServerTarget(List<F> fields) {
        Map<String, Object> root = new HashMap<>();
        Map<String, Long> checkboxCounts = new HashMap<>();
        for (F f : fields) {
            if ("checkbox".equals(f.type())) {
                checkboxCounts.merge(f.name(), 1L, Long::sum);
            }
        }
        Map<String, List<Object>> groups = new java.util.LinkedHashMap<>();
        for (F f : fields) {
            boolean group = "checkbox".equals(f.type()) && checkboxCounts.get(f.name()) > 1;
            if (group) {
                List<Object> checked = groups.computeIfAbsent(f.name(), k -> new ArrayList<>());
                if (f.checked()) {
                    checked.add(f.value());
                }
                continue;
            }
            if (("checkbox".equals(f.type()) || "radio".equals(f.type())) && !f.checked()) {
                continue;
            }
            setPath(root, f.name(), f.value());
        }
        groups.forEach((name, checked) -> {
            if (!checked.isEmpty()) {
                setPath(root, name, checked);
            }
        });
        return root;
    }

    @SuppressWarnings("unchecked")
    private static void setPath(Map<String, Object> root, String path, Object value) {
        List<Object> keys = new ArrayList<>();
        for (String segment : path.split("\\.")) {
            int bracket = segment.indexOf('[');
            keys.add(bracket < 0 ? segment : segment.substring(0, bracket));
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[(\\d+)\\]").matcher(segment);
            while (m.find()) {
                keys.add(Integer.parseInt(m.group(1)));
            }
        }
        Object container = root;
        for (int i = 0; i < keys.size(); i++) {
            Object key = keys.get(i);
            boolean last = i == keys.size() - 1;
            Object child = last ? value : (keys.get(i + 1) instanceof Integer ? new ArrayList<>() : new HashMap<String, Object>());
            if (key instanceof Integer index) {
                List<Object> list = (List<Object>) container;
                while (list.size() <= index) {
                    list.add(null);
                }
                if (last || list.get(index) == null) {
                    list.set(index, child);
                }
                container = list.get(index);
            } else {
                Map<String, Object> map = (Map<String, Object>) container;
                if (last) {
                    map.put((String) key, child);
                } else {
                    map.putIfAbsent((String) key, child);
                }
                container = map.get(key);
            }
        }
    }

    private static String toFieldsJson(List<F> fields) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < fields.size(); i++) {
            F f = fields.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"name\":").append(jsonString(f.name()))
                    .append(",\"type\":").append(jsonString(f.type()))
                    .append(",\"value\":").append(jsonString(f.value()))
                    .append(",\"checked\":").append(f.checked()).append('}');
        }
        return sb.append(']').toString();
    }

    private static String jsonString(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static S2FieldStep.BuilderStartStep<Object> sub() {
        return S2Validator.builder();
    }

    private static S2FieldStep.BuilderStartStep<Map<String, Object>> b() {
        return S2Validator.<Map<String, Object>>builder();
    }

    private static Arguments c(String description, Supplier<S2Validator<Map<String, Object>>> validator, F... fields) {
        return Arguments.of(description, validator, List.of(fields));
    }
}
