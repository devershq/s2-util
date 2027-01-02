package io.github.devers2.s2util.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;
import io.github.devers2.s2util.log.S2LoggerFactory;

/** 조건({@code when})과 비교 대상({@code DATE_AFTER} 등)에 적은 필드명이 틀리면 경고하는지 확인한다(경고는 클래스·이름당 한 번이라 시험마다 다른 이름을 쓴다). */
public class ReferenceTypoWarningTest {

    public record Row(String type, Integer qty, LocalDate start, LocalDate end) {
    }

    public record Address(String city) {
    }

    public record Order(String kind, LocalDate from, LocalDate to, List<Row> items, Address address) {
    }

    private static final Order ORDER = new Order(null, LocalDate.of(2027, 1, 2), null,
            List.of(new Row(null, 1, LocalDate.of(2027, 1, 2), null)), new Address("서울"));

    private final List<String> warnings = new CopyOnWriteArrayList<>();
    private final List<String> details = new CopyOnWriteArrayList<>();
    private Object originalFactory;

    @BeforeEach
    void captureLogs() throws Exception {
        Field factory = S2LogManager.class.getDeclaredField("factory");
        factory.setAccessible(true);
        originalFactory = factory.get(null);
        S2LogManager.setLoggerFactory(new S2LoggerFactory() {
            @Override
            public <T> S2Logger getLogger(Class<T> clazz) {
                return getLogger(clazz.getName());
            }

            @Override
            public S2Logger getLogger(String name) {
                return new S2Logger() {
                    @Override
                    public void log(String level, String message, Object[] args) {
                        if ("WARN".equals(level) && (name.endsWith("S2PropertyCheck") || name.endsWith("S2Rule"))) {
                            warnings.add(String.valueOf(args[0]));
                            details.add(Arrays.toString(args));
                        }
                    }

                    @Override
                    public boolean isDebugEnabled() {
                        return true;
                    }

                    @Override
                    public boolean isInfoEnabled() {
                        return true;
                    }

                    @Override
                    public boolean isWarnEnabled() {
                        return true;
                    }

                    @Override
                    public boolean isErrorEnabled() {
                        return true;
                    }
                };
            }
        });
    }

    @AfterEach
    void restoreLogs() {
        S2LogManager.setLoggerFactory((S2LoggerFactory) originalFactory);
    }

    private static <T> void validateTwice(S2Validator<T> validator, T target) {
        for (int i = 0; i < 2; i++) {
            validator.validateAll(target);
        }
    }

    @Test
    @DisplayName("최상위 필드의 조건과 날짜 비교 대상")
    void onTheTopLevel() {
        validateTwice(S2Validator.<Order>builder()
                .field("kind", "종류").rule(S2RuleType.REQUIRED).when("knd", "BOX")
                .field("from", "시작일").rule(S2RuleType.DATE_AFTER, "strt").rule(S2RuleType.DATE_BEFORE, "too")
                .build(), ORDER);
        assertEquals(List.of("knd", "strt", "too"), warnings);
    }

    @Test
    @DisplayName("행의 조건과 날짜 비교 대상. 행에도 바깥에도 없을 때만")
    void inRows() {
        validateTwice(S2Validator.<Order>builder()
                .field("items[].qty", "수량").rule(S2RuleType.REQUIRED).when("typ", "BOX")
                .field("items[].qty", "수량").rule(S2RuleType.REQUIRED).when("items[].tpe", "BOX")
                .field("items[].start", "시작일").rule(S2RuleType.DATE_BEFORE, "items[].ennd")
                // 행에 있는 이름, 바깥에만 있는 이름
                .field("items[].qty", "수량").rule(S2RuleType.REQUIRED).when("type", "BOX")
                .field("items[].qty", "수량").rule(S2RuleType.REQUIRED).when("kind", "BOX")
                .field("items[].start", "시작일").rule(S2RuleType.DATE_BEFORE, "to").rule(S2RuleType.DATE_BEFORE, "items[].end")
                .build(), ORDER);
        assertEquals(List.of("typ", "tpe", "ennd"), warnings);
    }

    @Test
    @DisplayName("하위 검증기의 조건은 바깥 객체의 필드도 가리킬 수 있다")
    void inSubValidators() {
        S2Validator<Address> address = S2Validator.<Address>builder()
                .field("city", "도시").rule(S2RuleType.MIN_LENGTH, 1).when("kind", "BOX")
                .field("city", "도시").rule(S2RuleType.MIN_LENGTH, 1).when("kindd", "BOX")
                .build();
        validateTwice(S2Validator.<Order>builder().field("address", "주소").rule(S2RuleType.NESTED, address).build(), ORDER);
        assertEquals(List.of("kindd"), warnings);
    }

    @Test
    @DisplayName("하위 검증기를 거는 규칙에 단 메시지는 쓰이지 않으므로 알린다. 내보낸 규칙을 되읽을 때는 아니다")
    void messageOnANestedRule() {
        S2Validator<Address> address = S2Validator.<Address>builder().field("city", "도시").rule(S2RuleType.REQUIRED).build();
        S2Validator<Order> validator = S2Validator.<Order>builder()
                .field("address", "주소").rule(S2RuleType.NESTED, address).ko("주소를 확인하십시오")
                .build();
        assertEquals(List.of("NESTED"), warnings);
        warnings.clear();
        S2Validator.fromJson(validator.getRulesJson());
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    public record Shift(LocalDate day, LocalTime since, LocalTime until, Boolean night, String from, String to) {
    }

    @Test
    @DisplayName("날짜 비교가 선언 때문에 아무것도 비교하지 못하면 한 번 알린다. 값은 로그에 남기지 않는다")
    void dateRuleThatComparesNothing() {
        Shift shift = new Shift(LocalDate.of(2026, 1, 2), LocalTime.of(9, 0), LocalTime.of(18, 0), true, "2026-01-01", "01/02/2026");
        validateTwice(S2Validator.<Shift>builder()
                .field("since", "시작 시각").rule(S2RuleType.DATE_AFTER, "day")
                .field("night", "야간").rule(S2RuleType.DATE_BEFORE, "day")
                .field("day", "날짜").rule(S2RuleType.DATE_AFTER, "night")
                .field("to", "끝").rule(S2RuleType.DATE_AFTER, "from")
                .build(), shift);
        assertEquals(List.of("since", "night", "day", "to"), warnings);
        assertEquals("[since, DATE_AFTER, day, LocalTime, LocalDate]", details.get(0));
        assertTrue(details.stream().noneMatch(each -> each.contains("01/02/2026") || each.contains("2026-01")), details.toString());
    }

    public record Stay(String from, String to, LocalTime since, LocalTime until) {
    }

    @Test
    @DisplayName("선언이 맞으면 알리지 않는다: 비교했거나, 잘못 적은 글자를 DATE 가 알리거나, 비교 대상만 잘못 적었을 때")
    void dateRuleThatIsDeclaredRight() {
        S2Validator<Stay> validator = S2Validator.<Stay>builder()
                .field("to", "끝").rule(S2RuleType.DATE).rule(S2RuleType.DATE_AFTER, "from")
                .field("until", "종료 시각").rule(S2RuleType.DATE_AFTER, "since")
                .build();
        for (Stay stay : List.of(new Stay("2026-01-01", "2026-01-02", LocalTime.of(9, 0), LocalTime.of(8, 0)),
                new Stay("2026-01-01", "01/02/2026", null, null), new Stay("01/01/2026", "2026-01-02", null, LocalTime.NOON))) {
            validateTwice(validator, stay);
        }
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    @DisplayName("번호를 적은 이름은 그 행의 필드도 찾아본 뒤 경고한다")
    void numberedName() {
        Order order = new Order("A", null, null, List.of(new Row("x", 1, null, LocalDate.of(2026, 1, 1))), null);
        validateTwice(S2Validator.<Order>builder()
                .field("items[0].end", "행 종료").rule(S2RuleType.DATE_AFTER, "start")
                .field("items[0].qty", "수량").rule(S2RuleType.EQUALS_FIELD, "qtty")
                .build(), order);
        assertEquals(List.of("qtty"), warnings);
    }

    public record Parcel(List<Row> items, List<Row> others, Map<String, Object> meta, Map<String, Object> none) {
    }

    @Test
    @DisplayName("점이 빠지거나 괄호가 닫히지 않거나 목록에 번호가 아닌 것을 적은 이름은 늘 빈 값이므로 알린다")
    void unreadableShape() {
        Row row = new Row(null, 9, null, null);
        validateTwice(S2Validator.<Parcel>builder()
                .field("items[0]qty", "수량").rule(S2RuleType.MAX_VALUE, 5)
                .field("items[0.qty", "수량").rule(S2RuleType.MAX_VALUE, 5)
                .field("items[x].qty", "수량").rule(S2RuleType.MAX_VALUE, 5)
                .field("items[1].qty", "수량").rule(S2RuleType.MAX_VALUE, 5).when("items[0]type", "BOX")
                // 없는 행과 다른 목록의 같은 번호 행은 모양이 맞고, Map 은 어떤 글자든 키가 될 수 있다
                .field("items[7].qty", "수량").rule(S2RuleType.MAX_VALUE, 5)
                .field("items[].qty", "수량").rule(S2RuleType.MAX_VALUE, 9).when("others[].type", "BOX")
                .field("meta.a[b]", "이름").rule(S2RuleType.MAX_LENGTH, 5)
                .field("none.a[b]", "이름").rule(S2RuleType.MAX_LENGTH, 5)
                .build(), new Parcel(List.of(row, row), List.of(row), Map.of(), null));
        assertEquals(List.of("items[0]qty", "items[0.qty", "items[x].qty", "items[0]type"), warnings);
    }

    public record Codes(Map<String, Row> byCode, Map<String, String> settings, Map<String, Row> none, java.util.Optional<Map<String, Row>> maybe, Row one) {
    }

    @Test
    @DisplayName("Map 의 키를 괄호로 적은 이름은 알리지 않고, Map 이 아닌 것에 적은 글자는 알린다")
    void mapKeysInBrackets() {
        Row row = new Row("A", 9, null, null);
        validateTwice(S2Validator.<Codes>builder()
                .field("byCode[A1].qty", "수량").rule(S2RuleType.MAX_VALUE, 9).when("byCode['A1'].type", "A")
                .field("byCode[없음].qty", "수량").rule(S2RuleType.MAX_VALUE, 9)
                .field("settings[mail.host]", "서버").rule(S2RuleType.MAX_LENGTH, 5)
                .field("settings[mail.port]", "포트").rule(S2RuleType.MAX_LENGTH, 5)
                .field("none[A1].qty", "수량").rule(S2RuleType.MAX_VALUE, 9)
                .field("maybe[B2].qty", "수량").rule(S2RuleType.MAX_VALUE, 9)
                .field("one[qty]", "수량").rule(S2RuleType.MAX_VALUE, 9)
                .field("byCode[A1]qty", "수량").rule(S2RuleType.MAX_VALUE, 9)
                .field("settings[mail.host", "서버").rule(S2RuleType.MAX_LENGTH, 5)
                .build(), new Codes(Map.of("A1", row), Map.of("mail.host", "h"), null, java.util.Optional.of(Map.of()), row));
        assertEquals(List.of("one[qty]", "byCode[A1]qty", "settings[mail.host"), warnings);
    }

    @Test
    @DisplayName("Map 은 없는 키가 정상이라 경고하지 않는다")
    void notForMaps() {
        validateTwice(S2Validator.<Map<String, Object>>builder()
                .field("name", "이름").rule(S2RuleType.REQUIRED).when("nothing", "BOX").build(), Map.of("name", "a"));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }
}
