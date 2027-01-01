package io.github.devers2.s2util.validation;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Creation-time validation of numeric rule criteria, platform-independent byte counting, and DATE value handling.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 숫자 규칙 기준값의 생성 시점 검증, 플랫폼 문자셋에 무관한 바이트 계산, DATE 값 처리를 확인합니다.
 */
public class RuleCriterionTest {

    @Test
    void nonFiniteOrNonNumericValueCriteriaAreRejectedAtCreation() {
        for (Object bad : new Object[] { Double.NaN, Double.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, "abc", "1,000", "NaN" }) {
            Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(S2RuleType.MIN_VALUE, bad), String.valueOf(bad));
            Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(S2RuleType.MAX_VALUE, bad), String.valueOf(bad));
        }
    }

    @Test
    void finiteValueCriteriaAreAccepted() {
        for (Object ok : new Object[] { 19, 19L, 2.5, "19", " 19 ", "-3.5e2", new java.math.BigDecimal("100.25") }) {
            Assertions.assertDoesNotThrow(() -> new S2Rule(S2RuleType.MIN_VALUE, ok), String.valueOf(ok));
        }
    }

    @Test
    void nonIntegerLengthAndByteCriteriaAreRejectedAtCreation() {
        for (S2RuleType type : new S2RuleType[] { S2RuleType.LENGTH, S2RuleType.MIN_LENGTH, S2RuleType.MAX_LENGTH,
                S2RuleType.MIN_BYTE, S2RuleType.MAX_BYTE }) {
            Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(type, "abc"), type.name());
            Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(type, 2.5), type.name());
            Assertions.assertDoesNotThrow(() -> new S2Rule(type, 5), type.name());
            Assertions.assertDoesNotThrow(() -> new S2Rule(type, "5"), type.name());
        }
    }

    @Test
    void negativeLengthByteAndSizeCriteriaAreRejectedAtCreation() {
        // 이전에는 MAX_LENGTH -1 이 생성되어 모든 값을 거부했다
        for (S2RuleType type : new S2RuleType[] { S2RuleType.LENGTH, S2RuleType.MIN_LENGTH, S2RuleType.MAX_LENGTH,
                S2RuleType.MIN_BYTE, S2RuleType.MAX_BYTE, S2RuleType.MIN_SIZE, S2RuleType.MAX_SIZE }) {
            Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(type, -1), type.name());
            Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(type, " -1 "), type.name());
            Assertions.assertDoesNotThrow(() -> new S2Rule(type, 0), type.name());
        }
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> S2Validator.fromJson("{\"schemaVersion\":1,\"fields\":[{\"name\":\"x\",\"rules\":[{\"type\":\"MAX_LENGTH\",\"value\":-1}]}]}"));
    }

    @Test
    void aCriterionThatTheRuleDoesNotUseIsRejectedAtCreation() {
        // 이전에는 조용히 버려, 메시지 키나 날짜 형식을 준 줄 알고 지나갔다
        for (S2RuleType type : new S2RuleType[] { S2RuleType.REQUIRED, S2RuleType.ASSERT_TRUE, S2RuleType.ASSERT_FALSE,
                S2RuleType.EMAIL, S2RuleType.NUMBER, S2RuleType.DATE, S2RuleType.TEL_NO, S2RuleType.PASSWORD, S2RuleType.NWINO }) {
            var e = Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(type, "my.key"), type.name());
            Assertions.assertTrue(e.getMessage().contains("rule(" + type + ", null, key)"), e.getMessage());
            Assertions.assertDoesNotThrow(() -> new S2Rule(type, null), type.name());
            Assertions.assertDoesNotThrow(() -> new S2Rule(type, ""), type.name());
        }
        // 검증번호 검사 여부만 받는 규칙
        for (S2RuleType type : new S2RuleType[] { S2RuleType.JUMIN, S2RuleType.BIZRNO }) {
            for (Object ok : new Object[] { true, false, "true", " FALSE ", "" }) {
                Assertions.assertDoesNotThrow(() -> new S2Rule(type, ok), type + " " + ok);
            }
            for (Object bad : new Object[] { "Y", 1, "checksum" }) {
                Assertions.assertThrows(IllegalArgumentException.class, () -> new S2Rule(type, bad), type + " " + bad);
            }
        }
    }

    @Test
    void integerCriterionWithSurroundingWhitespaceIsAcceptedAtCreationAndValidation() {
        // Creation and validation parse the same way, so " 5" never passes creation and then fails at validation. | 생성과 판정이 같은 방식으로 파싱하므로 " 5"가 생성은 통과하고 판정에서 실패하는 일이 없음
        for (S2RuleType type : new S2RuleType[] { S2RuleType.LENGTH, S2RuleType.MIN_LENGTH, S2RuleType.MAX_LENGTH,
                S2RuleType.MIN_BYTE, S2RuleType.MAX_BYTE }) {
            Assertions.assertDoesNotThrow(() -> new S2Rule(type, " 5 "), type.name());
        }
        Assertions.assertTrue(S2Validator.check("abcde").rule(S2RuleType.MAX_LENGTH, " 5 ").validate());
        Assertions.assertFalse(S2Validator.check("abcdef").rule(S2RuleType.MAX_LENGTH, " 5 ").validate());
        Assertions.assertTrue(S2Validator.check("abcde").rule(S2RuleType.LENGTH, "5 ").validate());
        Assertions.assertFalse(S2Validator.check("가나").rule(S2RuleType.MAX_BYTE, " 5").validate());
    }

    @Test
    void rulesJsonNeverContainsNonFiniteNumbers() {
        // Previously MAX_VALUE NaN produced "value":NaN, invalid JSON that disabled client validation for the whole form. | 이전에는 "value":NaN 이 나가 폼 전체의 클라이언트 검증이 꺼졌음
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> S2Validator.<Map<String, Object>>builder().field("x", "x").rule(S2RuleType.MAX_VALUE, Double.NaN).build());
        String json = S2Validator.<Map<String, Object>>builder().field("x", "x").rule(S2RuleType.MAX_VALUE, 100).build()
                .getRulesJson(Locale.KOREAN);
        Assertions.assertFalse(json.contains("NaN") || json.contains("Infinity"), json);
    }

    @Test
    void dateAcceptsOldDatesAndDateObjects() {
        Assertions.assertTrue(S2Validator.check(java.time.LocalDate.of(1925, 1, 1)).rule(S2RuleType.DATE).validate());
        Assertions.assertTrue(S2Validator.check(new java.util.Date()).rule(S2RuleType.DATE).validate());
        Assertions.assertTrue(S2Validator.check(java.sql.Date.valueOf("1900-01-01")).rule(S2RuleType.DATE).validate());
        Assertions.assertFalse(S2Validator.check(java.time.LocalTime.NOON).rule(S2RuleType.DATE).validate());
    }

    @Test
    void byteRulesCountUtf8BytesRegardlessOfPlatformCharset() {
        // "한글" is 6 bytes in UTF-8 (4 in MS949). The client counts UTF-8 via Blob, so the server must too. | "한글"은 UTF-8 6바이트(MS949 4바이트). 클라이언트가 Blob 으로 UTF-8 을 세므로 서버도 같아야 함
        Assertions.assertFalse(S2Validator.check("한글").rule(S2RuleType.MAX_BYTE, 5).validate());
        Assertions.assertTrue(S2Validator.check("한글").rule(S2RuleType.MAX_BYTE, 6).validate());
        Assertions.assertTrue(S2Validator.check("한글").rule(S2RuleType.MIN_BYTE, 6).validate());
    }

    @Test
    void aNameWithTwoWildcardsIsRejected() {
        // 안쪽 목록을 펼치지 않아 규칙이 조용히 통과하던 이름 — 만들 때 거부하고 EACH 를 안내한다
        var field = Assertions.assertThrows(IllegalArgumentException.class,
                () -> S2Validator.<Object>builder().field("orders[].items[].qty"));
        Assertions.assertTrue(field.getMessage().contains("field(\"orders[].items\").rule(EACH"), field.getMessage());
        Assertions.assertThrows(IllegalArgumentException.class, () -> S2Validator.of(Map.of(), false).field("a[].b[]"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> S2Validator.<Object>builder().field("x")
                .rule(S2RuleType.REQUIRED).when("a[].b[].c", "Y"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> S2Validator.fromJson(
                "{\"schemaVersion\":1,\"fields\":[{\"name\":\"a[].b[].c\",\"label\":\"c\",\"rules\":[{\"type\":\"REQUIRED\"}]}]}"));

        // 안내한 방법은 안쪽 행까지 검증한다
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("orders[].items", "품목").rule(S2RuleType.EACH, S2Validator.<Map<String, Object>>builder()
                        .field("qty", "수량").rule(S2RuleType.MIN_VALUE, 1).build())
                .build();
        var result = validator.validateAll(Map.of("orders", java.util.List.of(
                Map.of("items", java.util.List.of(Map.of("qty", 1), Map.of("qty", 0))))));
        Assertions.assertEquals(java.util.List.of("orders[0].items[1].qty"),
                result.getErrors().stream().map(S2Validator.S2ValidationError::fieldName).toList());
    }
}
