package io.github.devers2.s2util.validation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;

import org.graalvm.polyglot.Context;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Judgements of s2.validator.js that cannot be compared through a plain value: browser time zone, {@code Date} objects,
 * arrays of mixed values, prototype-less data and input length limits. Runs in the America/New_York zone, where 02:30 on
 * 2024-03-10 does not exist.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 값 하나로 비교할 수 없는 s2.validator.js 의 판정을 확인합니다: 브라우저 시간대, {@code Date} 객체, 여러 종류가 섞인 배열, 프로토타입 없는
 * 데이터, 입력 길이 상한. 2024-03-10 02:30 이 없는 America/New_York 시간대로 실행합니다.
 */
class ClientOnlyJudgementTest {

    private static Context js;

    @BeforeAll
    static void setup() throws IOException {
        js = Context.newBuilder("js").timeZone(ZoneId.of("America/New_York")).option("engine.WarnInterpreterOnly", "false").build();
        String source;
        try (InputStream is = ClientOnlyJudgementTest.class.getResourceAsStream("/META-INF/resources/s2-util/js/s2.validator.js")) {
            source = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        source = source.replaceAll("export\\s+const\\s+", "const ").replace("initS2Validator();", "");
        js.eval("js", "var console = { log() {}, warn() {}, error() {} };");
        js.eval("js", source + """

                globalThis.valid = (data, type, value) =>
                    !('x' in S2Validator.check([{ name: 'x', rules: [{ type, value, message: 'm' }] }], data));
                """);
    }

    @AfterAll
    static void tearDown() {
        js.close();
    }

    private static void assertValid(boolean expected, String script) {
        Assertions.assertEquals(expected, js.eval("js", script).asBoolean(), script);
    }

    @Test
    void timesSkippedByDaylightSavingAreComparedAsWritten() {
        // 현지 시간으로 만들면 02:30 이 03:30 으로 밀려 03:00 보다 뒤가 된다
        assertValid(true, "valid({ x: '2024-03-10T02:30', y: '2024-03-10T03:00' }, 'DATE_BEFORE', 'y')");
        assertValid(false, "valid({ x: '2024-03-10T02:30', y: '2024-03-10T03:00' }, 'DATE_AFTER', 'y')");
        assertValid(true, "valid({ x: new Date(2024, 2, 9, 23, 0), y: '2024-03-10' }, 'DATE_BEFORE', 'y')");
        assertValid(true, "valid({ x: '20240229' }, 'DATE')");
        assertValid(false, "valid({ x: '20230229' }, 'DATE')");
    }

    @Test
    void equalsFieldComparesArraysByTrimmedTextAndDatesByTime() {
        assertValid(true, "valid({ x: ['b ', 'a'], y: ['a', 'b'] }, 'EQUALS_FIELD', 'y')");
        assertValid(true, "valid({ x: [1, null], y: ['', '1'] }, 'EQUALS_FIELD', 'y')");
        assertValid(false, "valid({ x: ['a,b'], y: ['a', 'b'] }, 'EQUALS_FIELD', 'y')");
        assertValid(true, "valid({ x: new Date(5), y: new Date(5) }, 'EQUALS_FIELD', 'y')");
        assertValid(false, "valid({ x: new Date(5), y: new Date(6) }, 'EQUALS_FIELD', 'y')");
    }

    @Test
    void prototypeLessObjectsAreExpandedLikePlainObjects() {
        assertValid(true, "!('a.b' in S2Validator.check([{ name: 'a.b', rules: [{ type: 'REQUIRED', message: 'm' }] }],"
                + " Object.assign(Object.create(null), { a: Object.assign(Object.create(null), { b: 'v' }) })))");
    }

    @Test
    void overlongEmailsAndNumbersAreRejected() {
        String local = "'a@' + 'b'.repeat(%d) + '.com'"; // 6자 + 반복 횟수
        assertValid(false, "valid({ x: " + local.formatted(315) + " }, 'EMAIL')");
        assertValid(true, "valid({ x: '1'.repeat(1000) }, 'MIN_VALUE', 1)");
        assertValid(false, "valid({ x: '1'.repeat(1001) }, 'MIN_VALUE', 1)");
        assertValid(false, "valid({ x: '1'.repeat(1001) }, 'MAX_VALUE', '9'.repeat(1000))");
        assertValid(true, "valid({ x: ' '.repeat(1000) + '5' }, 'MIN_VALUE', 1)");
    }
}
