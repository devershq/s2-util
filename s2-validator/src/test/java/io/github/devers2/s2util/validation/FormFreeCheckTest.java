package io.github.devers2.s2util.validation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.json.S2JsonUtil;

/**
 * {@code S2Validator.check(rules, data)} with typed application state (numbers, booleans, nested rows) judges like the
 * server, which receives the same JSON.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 타입이 있는 애플리케이션 상태(숫자, 불리언, 중첩 행)에 대한 {@code S2Validator.check(rules, data)}가 같은 JSON 을 받는 서버와 같게
 * 판정하는지 확인합니다.
 */
public class FormFreeCheckTest {

    private static Context js;

    @BeforeAll
    static void setUp() throws IOException {
        String source;
        try (InputStream is = FormFreeCheckTest.class.getResourceAsStream("/META-INF/resources/s2-util/js/s2.validator.js")) {
            source = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        js = Context.newBuilder("js").allowHostAccess(HostAccess.ALL).option("engine.WarnInterpreterOnly", "false").build();
        // No DOM at all: check() must not need one | DOM 이 전혀 없음: check()는 DOM 이 필요 없어야 함
        js.eval("js", "var console = { log() {}, warn() {}, error() {} };");
        js.eval("js", source.replaceAll("export\\s+const\\s+", "const ") + "\nglobalThis.__S2Validator = S2Validator;\n"
                + "globalThis.__engine = { flattenData, bracketedKeys, indexParts, collectErrors, toFieldRules };\n");
    }

    @AfterAll
    static void tearDown() {
        js.close();
    }

    private static S2Validator<Map<String, Object>> rules() {
        S2Validator<Map<String, Object>> item = S2Validator.<Map<String, Object>>builder()
                .field("qty", "수량").rule(S2RuleType.MIN_VALUE, 1)
                .build();
        return S2Validator.<Map<String, Object>>builder()
                .field("name", "이름")
                .field("age", "나이").rule(S2RuleType.MIN_VALUE, 19)
                .field("agree", "동의").rule(S2RuleType.ASSERT_TRUE)
                .field("tags", "태그").rule(S2RuleType.REQUIRED)
                .field("items", "품목").rule(S2RuleType.EACH, item)
                .field("rows[].code", "코드").rule(S2RuleType.REQUIRED).rule(S2RuleType.MAX_LENGTH, 3)
                .field("address", "주소").rule(S2RuleType.NESTED, S2Validator.<Object>builder()
                        .field("zip", "우편번호").rule(S2RuleType.ZIP).build())
                .field("memo", "메모").rule(S2RuleType.REQUIRED).when("age", S2Operator.LT, 19)
                .build();
    }

    private static Set<String> server(Map<String, Object> data) {
        Set<String> invalid = new TreeSet<>();
        rules().validate(data, e -> invalid.add(e.fieldName()), Locale.KOREAN);
        return invalid;
    }

    private static Value check(Object rules, Object data) {
        return js.eval("js", "(r, d) => __S2Validator.check(r, JSON.parse(d))").execute(rules, S2JsonUtil.toJson(data));
    }

    private static Set<String> client(Map<String, Object> data) {
        return new TreeSet<>(check(rules().getRulesJson(Locale.KOREAN), data).getMemberKeys());
    }

    @Test
    void typedStateIsJudgedLikeTheServer() {
        Map<String, Object> data = new HashMap<>();
        data.put("name", "");
        data.put("age", 17);
        data.put("agree", false);
        data.put("tags", List.of());
        data.put("items", List.of(Map.of("qty", 0), Map.of("qty", 3)));
        data.put("rows", List.of(Map.of("code", "ABCD"), Map.of("code", "AB")));
        data.put("address", Map.of("zip", "12"));
        Set<String> expected = server(data);
        Assertions.assertEquals(Set.of("name", "age", "agree", "tags", "items[0].qty", "rows[0].code", "address.zip", "memo"),
                expected);
        Assertions.assertEquals(expected, client(data));
    }

    @Test
    void validStateHasNoErrors() {
        Map<String, Object> data = Map.of("name", "홍길동", "age", 20, "agree", true, "tags", List.of("a"),
                "items", List.of(Map.of("qty", 1)), "rows", List.of(Map.of("code", "A")), "address", Map.of("zip", "12345"));
        Assertions.assertEquals(Set.of(), server(data));
        Assertions.assertEquals(Set.of(), client(data));
    }

    @Test
    void missingFieldsAreEmptyButMissingObjectsAreSkipped() {
        // name missing → required error; address missing → its fields are not validated (like the server) | name 없음 → 필수 오류, address 없음 → 그 아래는 검증 안 함
        Map<String, Object> data = Map.of("age", 20, "agree", true, "tags", List.of("a"));
        Assertions.assertEquals(Set.of("name"), server(data));
        Assertions.assertEquals(Set.of("name"), client(data));
    }

    /** 펼친 키만 있는 데이터(폼 파라미터 맵)를 서버와 브라우저가 같게 본다. 이전에는 서버가 목록의 행과 하위 객체를 아예 보지 않았다 */
    @Test
    void flatKeysAreJudgedLikeNestedData() {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("name", "a");
        data.put("age", 20);
        data.put("agree", true);
        data.put("tags[0]", "x");
        data.put("items[0].qty", 1);
        data.put("items[2].qty", 0);
        data.put("items[2000000000].qty", 0); // 번호를 자리로 쓰는 목록을 만들면 메모리가 모자란다
        data.put("rows[1].code", "ABCD");
        data.put("rows[3].other", "");
        data.put("address.zip", "12");
        Set<String> expected = Set.of("items[2].qty", "items[2000000000].qty", "rows[1].code", "rows[3].code", "address.zip");
        Assertions.assertEquals(expected, server(data));
        Assertions.assertEquals(expected, client(data));
    }

    @Test
    void sizeAndPresenceOfAListOrObjectThatExistsOnlyUnderFlatKeys() {
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("items", "품목").rule(S2RuleType.REQUIRED).rule(S2RuleType.MIN_SIZE, 2).rule(S2RuleType.MAX_SIZE, 3)
                .field("address", "주소").rule(S2RuleType.REQUIRED)
                .field("orders[].lines", "줄").rule(S2RuleType.MIN_SIZE, 2)
                .build();
        record Case(Map<String, Object> data, Set<String> expected) {}
        for (Case c : List.of(
                new Case(Map.of(), Set.of("items", "address")),
                new Case(Map.of("items[0].qty", 1, "address.zip", ""), Set.of("items")),
                new Case(Map.of("items[0].qty", 1, "items[0].id", 2, "items[5].qty", 1, "address.zip", ""), Set.of()),
                new Case(Map.of("items[0]", 1, "items[1]", 1, "items[2]", 1, "items[3]", 1, "address.geo.lat", 1), Set.of("items")),
                new Case(Map.of("items", List.of(1, 2), "address", Map.of("zip", 1), "orders[0].lines[0].v", 1, "orders[1].lines[0].v", 1,
                        "orders[1].lines[1].v", 1), Set.of("orders[0].lines")))) {
            Set<String> server = new TreeSet<>();
            validator.validate(c.data(), e -> server.add(e.fieldName()), Locale.KOREAN);
            Assertions.assertEquals(c.expected(), server, "server " + c.data());
            Assertions.assertEquals(c.expected(), new TreeSet<>(check(validator.getRulesJson(Locale.KOREAN), c.data()).getMemberKeys()),
                    "client " + c.data());
        }
    }

    /** 이름이 자바스크립트 객체에 원래 있는 것과 같은 필드. 이전에는 오류를 모으다 예외가 나거나, 값이 없는데 있는 것으로 보았다 */
    @Test
    void fieldNamesThatEveryJsObjectHas() {
        for (String name : List.of("constructor", "toString", "valueOf", "hasOwnProperty", "__proto__")) {
            S2Validator<Map<String, Object>> row = S2Validator.<Map<String, Object>>builder()
                    .field("qty", "수량").rule(S2RuleType.REQUIRED).build();
            S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                    .field(name, "이름").rule(S2RuleType.REQUIRED)
                    .field(name + "[].qty", "수량").rule(S2RuleType.REQUIRED)
                    .field("same", "확인").rule(S2RuleType.EQUALS_FIELD, name)
                    .field("memo", "메모").rule(S2RuleType.REQUIRED).when(name, S2Operator.EMPTY)
                    .field("note", "비고").rule(S2RuleType.REQUIRED).when("box." + name, S2Operator.EMPTY)
                    .field("box", "상자").rule(S2RuleType.NESTED, S2Validator.<Map<String, Object>>builder()
                            .field(name, "안쪽").rule(S2RuleType.NESTED, row).build())
                    .build();
            record Case(Map<String, Object> data, Set<String> expected) {}
            for (Case c : List.of(
                    new Case(Map.of(), Set.of(name, "memo", "note")),
                    new Case(Map.of(name, "", "same", "a"), Set.of(name, "same", "memo", "note")),
                    new Case(Map.of(name, "a", "same", "a", "box", Map.of(name, Map.of("qty", ""))), Set.of("box." + name + ".qty")),
                    new Case(Map.of(name, List.of(Map.of("qty", ""), Map.of("qty", 1))), Set.of(name + "[0].qty", "note")),
                    new Case(Map.of(name + "[0].qty", "", "box.x", 1), Set.of(name + "[0].qty", "note")))) {
                Set<String> server = new TreeSet<>();
                validator.validate(c.data(), e -> server.add(e.fieldName()), Locale.KOREAN);
                Assertions.assertEquals(c.expected(), server, "server " + c.data());
                Assertions.assertEquals(c.expected(), new TreeSet<>(check(validator.getRulesJson(Locale.KOREAN), c.data()).getMemberKeys()),
                        "client " + c.data());
            }
        }
        // 돌려주는 오류는 애플리케이션이 쓰는 값이라 일반 객체여야 한다
        Value errors = check(rules().getRulesJson(Locale.KOREAN), Map.of());
        Assertions.assertTrue(js.eval("js", "e => e.hasOwnProperty('name') && Object.getPrototypeOf(e) === Object.prototype")
                .execute(errors).asBoolean());
    }

    @Test
    void amountsWithThousandsSeparators() {
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("reason", "사유").rule(S2RuleType.REQUIRED).when("price", S2Operator.GTE, 1_000_000)
                .field("exact", "정확히").rule(S2RuleType.REQUIRED).when("price", 1_000_000)
                .build();
        for (Object price : new Object[] { "1,000,000", 1_000_000, "1000000", new java.math.BigDecimal("1000000.0") }) {
            Map<String, Object> data = Map.of("price", price);
            Set<String> server = new TreeSet<>();
            validator.validate(data, e -> server.add(e.fieldName()), Locale.KOREAN);
            Assertions.assertEquals(Set.of("reason", "exact"), server, String.valueOf(price));
            Assertions.assertEquals(server, new TreeSet<>(check(validator.getRulesJson(Locale.KOREAN), data).getMemberKeys()),
                    String.valueOf(price));
        }

        // 값 규칙은 @NumberFormat 필드에서 숫자를 보는 서버가 받을 값을 브라우저가 막지 않는다. 글자로 받은 서버는 거부한다
        S2Validator<Map<String, Object>> range = S2Validator.<Map<String, Object>>builder()
                .field("price", "금액").rule(S2RuleType.MIN_VALUE, 1000).rule(S2RuleType.MAX_VALUE, 5_000_000).build();
        String rules = range.getRulesJson(Locale.KOREAN);
        for (String text : new String[] { "1,000", "5,000,000", "+1,234.50" }) {
            Assertions.assertFalse(check(rules, Map.of("price", text)).hasMember("price"), text);
            Assertions.assertTrue(range.validateAll(Map.of("price", new java.math.BigDecimal(text.replace(",", "")))).isValid(), text);
            Assertions.assertFalse(range.validateAll(Map.of("price", text)).isValid(), text);
        }
        for (String text : new String[] { "999", "1,00", "10,00,000", "1,000,", ",100", "5,000,001", "1,000원" }) {
            Assertions.assertTrue(check(rules, Map.of("price", text)).hasMember("price"), text);
        }
    }

    @Test
    void messagesAndFlatKeysAndBadRules() {
        Value errors = check(rules().getRulesJson(Locale.KOREAN), Map.of("age", 20, "agree", true, "tags", List.of("a")));
        Assertions.assertEquals("이름은 필수 입력 항목입니다.", errors.getMember("name").getArrayElement(0).asString());

        Value flat = check(rules().getRulesJson(Locale.KOREAN),
                Map.of("name", "a", "age", 20, "agree", true, "tags", List.of("a"), "items[0].qty", 0));
        Assertions.assertEquals(Set.of("items[0].qty"), new TreeSet<>(flat.getMemberKeys()));

        Assertions.assertTrue(check("not json", Map.of()).hasMember("__system_error__"));
    }

    @Test
    void liveValidationOfOneFieldGivesTheSameMessagesAsTheWholeForm() {
        S2Validator<Map<String, Object>> tag = S2Validator.<Map<String, Object>>builder()
                .field("t", "태그").rule(S2RuleType.REQUIRED).rule(S2RuleType.EQUALS_FIELD, "code").build();
        S2Validator<Map<String, Object>> row = S2Validator.<Map<String, Object>>builder()
                .field("code", "코드").rule(S2RuleType.REQUIRED).rule(S2RuleType.MAX_LENGTH, 2)
                .field("tags", "태그 목록").rule(S2RuleType.EACH, tag)
                .field("addr", "주소").rule(S2RuleType.NESTED, S2Validator.<Object>builder()
                        .field("zip", "우편번호").rule(S2RuleType.ZIP).build())
                .build();
        S2Validator<Map<String, Object>> rules = S2Validator.<Map<String, Object>>builder()
                .field("title", "제목").rule(S2RuleType.REQUIRED)
                .field("rows", "행").rule(S2RuleType.EACH, row)
                .field("rows[].memo", "메모").rule(S2RuleType.REQUIRED).when("rows[].code", "ABC")
                .field("rows[].tags", "태그 목록").rule(S2RuleType.EACH, tag)
                .field("title", "제목").rule(S2RuleType.MIN_LENGTH, 1).rule(S2RuleType.REQUIRED).when("rows", S2Operator.NOT_EMPTY)
                .field("rows[].memo", "메모").rule(S2RuleType.REQUIRED).when("rows[].tags", S2Operator.NOT_EMPTY).and("rows", S2Operator.NOT_EMPTY)
                .field("rows[].code", "코드").rule(S2RuleType.MAX_LENGTH, 1).when("rows[].tags", S2Operator.EMPTY)
                .build();
        List<Object> rows = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) { // rows[1] 과 rows[10] 이 섞이지 않는지도 본다
            rows.add(Map.of("code", i % 2 == 0 ? "ABC" : "A", "memo", "", "addr", Map.of("zip", i % 3 == 0 ? "1" : "12345"),
                    "tags", List.of(Map.of("t", ""), Map.of("t", "A"))));
        }
        String mismatches = js.eval("js", """
                (rulesJson, data) => {
                  const { flattenData, bracketedKeys, indexParts, collectErrors, toFieldRules } = __engine;
                  const rules = toFieldRules(JSON.parse(rulesJson));
                  const nested = flattenData(JSON.parse(data), bracketedKeys(rules));
                  // 폼에는 목록·객체 이름의 칸이 없다
                  const form = Object.fromEntries(Object.entries(nested).filter(([, v]) => typeof v !== 'object'));
                  const judge = (flat, only) => collectErrors(rules, flat,
                    (n) => (n in flat ? { present: true, value: flat[n] } : { present: false }), () => indexParts(Object.keys(flat)), only);
                  const whole = judge(form);
                  if (JSON.stringify(whole) !== JSON.stringify(judge(nested))) return 'the form differs from nested data';
                  const wrong = [nested, form].map((flat) => Object.keys(flat).filter((n) => {
                    const one = judge(flat, n);
                    return JSON.stringify(one[n]) !== JSON.stringify(whole[n]) || Object.keys(one).some((k) => k !== n);
                  })).flat();
                  return Object.keys(whole).length < 30 || whole.title.length !== 2 ? 'too few errors' : wrong.join();
                }""").execute(rules.getRulesJson(Locale.KOREAN), S2JsonUtil.toJson(Map.of("title", "", "rows", rows))).asString();
        Assertions.assertEquals("", mismatches);
    }

    @Test
    void conditionEqualityIsJudgedLikeTheServerForEveryValueType() {
        List<Object> criteria = List.of(1, 1L, 1.0, new java.math.BigDecimal("1.00"), "1", "01", "A", true, "true", 2.5);
        List<Object> values = new java.util.ArrayList<>(List.of(1, 1L, 1.0, new java.math.BigDecimal("1.00"), 2.5, 0,
                "1", " 1 ", "1.0", "01", "2.50", "A", true, false, "TRUE", "", List.of("1", "2"), List.of(1, 2)));
        values.add(java.util.Arrays.asList(null, "1"));
        for (Object criterion : criteria) {
            for (Object value : values) {
                Map<String, Object> data = new HashMap<>();
                data.put("c", value);
                for (S2Condition condition : List.of(new S2Condition("c", criterion),
                        new S2Condition("c", S2Operator.NE, criterion), new S2Condition("c", S2Operator.IN, List.of("Z", criterion)))) {
                    S2Validator<Map<String, Object>> rule = S2Validator.<Map<String, Object>>builder()
                            .field("memo", "메모").rule(S2RuleType.REQUIRED)
                            .when(condition.fieldName(), condition.operator(), condition.value()).build();
                    boolean server = !rule.validate(data, e -> { }, Locale.KOREAN);
                    boolean client = check(rule.getRulesJson(Locale.KOREAN), data).hasMember("memo");
                    Assertions.assertEquals(server, client, condition.operator() + " 조건 값 " + criterion + "("
                            + criterion.getClass().getSimpleName() + "), 필드 값 " + value);
                }
            }
        }
    }
}
