package io.github.devers2.s2util.json;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.json.S2JsonUtil.Feature;

/** S2JsonUtil 의 제네릭 타입 풀이, Map 키, 주석, 문자열·생성자 매핑 회귀 시험 */
class S2JsonMappingFixesTest {

    public static class User {
        public String name;
    }

    public static class Api<T> {
        public String code;
        public T data;
        public List<T> items;
        public Map<String, List<T>> groups;
        public T[] array;
        public Optional<T> maybe;
        public List<? extends T> wild;
    }

    public static class UserApi extends Api<User> {
    }

    public static class MiddleApi<A, B> extends Api<B> {
        public A extra;
    }

    public static class DeepApi extends MiddleApi<Integer, User> {
    }

    public record Page<T>(List<T> items, T first) {
    }

    public record Holder(Page<User> page, Api<List<User>> nested, List<? extends Page<User>> pages) {
    }

    public static class UserList extends ArrayList<User> {
        private static final long serialVersionUID = 1L;
    }

    public static class ByName<V> extends HashMap<String, V> {
        private static final long serialVersionUID = 1L;
    }

    public static class Containers {
        public UserList list;
        public ByName<User> byName;
    }

    public static class Bounded<T extends User> {
        public T value;
    }

    public static class Loose {
        public Api<?> any;
        public Bounded<?> bounded;
        public Object object;
        public List<?> list;
        @SuppressWarnings("rawtypes")
        public List raw;
    }

    @Test
    void typeVariablesAreResolvedFromTheSuperclass() {
        UserApi api = S2JsonUtil.fromJson("""
                {"code":"ok","data":{"name":"a"},"items":[{"name":"b"}],"groups":{"g":[{"name":"c"}]},
                 "array":[{"name":"d"}],"maybe":{"name":"e"},"wild":[{"name":"f"}]}""", UserApi.class);
        assertEquals("a", api.data.name);
        assertEquals("b", api.items.get(0).name);
        assertEquals("c", api.groups.get("g").get(0).name);
        assertEquals("d", api.array[0].name);
        assertEquals("e", api.maybe.orElseThrow().name);
        assertEquals("f", api.wild.get(0).name);

        DeepApi deep = S2JsonUtil.fromJson("{\"extra\":3,\"data\":{\"name\":\"z\"}}", DeepApi.class);
        assertEquals(3, deep.extra);
        assertEquals("z", deep.data.name);
    }

    @Test
    void typeVariablesAreResolvedFromFieldsAndRecordComponents() {
        Holder h = S2JsonUtil.fromJson("""
                {"page":{"items":[{"name":"a"}],"first":{"name":"b"}},"nested":{"data":[{"name":"c"}]},
                 "pages":[{"items":[{"name":"d"}]}]}""", Holder.class);
        assertEquals("a", h.page().items().get(0).name);
        assertEquals("b", h.page().first().name);
        assertEquals("c", h.nested().data.get(0).name);
        assertEquals("d", h.pages().get(0).items().get(0).name);
    }

    @Test
    void elementTypesOfCollectionSubclassesAreResolved() {
        Containers c = S2JsonUtil.fromJson("{\"list\":[{\"name\":\"a\"}],\"byName\":{\"k\":{\"name\":\"b\"}}}", Containers.class);
        assertEquals("a", c.list.get(0).name);
        assertEquals("b", c.byName.get("k").name);
    }

    @Test
    void anUnresolvedTypeVariableFailsInsteadOfLeavingAMap() {
        S2JsonException e = assertThrows(S2JsonException.class,
                () -> S2JsonUtil.fromJson("{\"data\":{\"name\":\"a\"}}", Api.class));
        assertTrue(e.getMessage().contains("type variable T") && e.getMessage().contains("$.data"), e.getMessage());
        assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson("{\"wild\":[{\"name\":\"a\"}]}", Api.class));
        // 값이 없거나 null 이면 타입을 몰라도 된다
        assertNull(S2JsonUtil.fromJson("{\"code\":\"ok\",\"data\":null}", Api.class).data);
    }

    @Test
    void wildcardsRawTypesAndObjectKeepParsedValues() {
        Loose l = S2JsonUtil.fromJson("""
                {"any":{"data":{"name":"a"}},"bounded":{"value":{"name":"b"}},"object":{"x":1},"list":[{"x":1}],"raw":[{"x":1}]}""",
                Loose.class);
        assertEquals(Map.of("name", "a"), l.any.data);
        assertEquals("b", l.bounded.value.name);
        assertEquals(Map.of("x", 1L), l.object);
        assertEquals(List.of(Map.of("x", 1L)), l.list);
        assertEquals(List.of(Map.of("x", 1L)), l.raw);
    }

    public static class Keys {
        public Map<Integer, String> ints;
        public Map<LocalDate, Integer> days;
        public Map<Boolean, String> flags;
        public Map<Character, String> chars;
        public Map<Date, String> dates;
        public Map<UUID, String> ids;
        public Map<Duration, String> durations;
    }

    @Test
    void anOverlongNumericMapKeyIsRejectedQuickly() {
        String json = "{\"ints\":{\"" + "9".repeat(200_000) + "\":\"v\"}}";
        S2JsonException e = assertTimeoutPreemptively(java.time.Duration.ofSeconds(1),
                () -> assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson(json, Keys.class)));
        assertTrue(e.getMessage().length() < 1000, "the message must not repeat the whole key: " + e.getMessage().length());
        assertEquals("v", S2JsonUtil.fromJson("{\"ints\":{\"12\":\"v\"}}", Keys.class).ints.get(12));
    }

    @Test
    void mapKeysAreReadBackAsWritten() {
        Keys k = new Keys();
        k.days = Map.of(LocalDate.of(2026, 1, 2), 3);
        k.flags = Map.of(true, "t");
        k.chars = Map.of('c', "x");
        k.dates = Map.of(new Date(1234L), "d");
        k.ids = Map.of(new UUID(1, 2), "u");
        k.durations = Map.of(Duration.ofMinutes(5), "m");
        String json = S2JsonUtil.toJson(k);
        assertTrue(json.contains("\"2026-01-02\":3"), json);
        Keys read = S2JsonUtil.fromJson(json, Keys.class);
        assertEquals(k.days, read.days);
        assertEquals(k.flags, read.flags);
        assertEquals(k.chars, read.chars);
        assertEquals(k.dates, read.dates);
        assertEquals(k.ids, read.ids);
        assertEquals(k.durations, read.durations);
        assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson("{\"flags\":{\"yes\":\"t\"}}", Keys.class));
        assertThrows(S2JsonException.class, () -> S2JsonUtil.toJson(Map.of(new Object(), 1)));
    }

    @Test
    void lineCommentsEndAtEveryLineTerminator() {
        Map<String, Object> expected = Map.of("a", 1L, "b", 2L);
        for (String eol : List.of("\n", "\r", "\r\n", "\u2028", "\u2029")) {
            assertEquals(expected, S2JsonUtil.parse("{a:1, // c" + eol + " b:2}", Feature.JSON5));
        }
        assertEquals(expected, S2JsonUtil.parse("{\"a\":1, // c\r \"b\":2}", Feature.ALLOW_JAVA_COMMENTS));
    }

    @Test
    void stringsWithAndWithoutEscapesParseTheSame() {
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("", "");
        expected.put("plain 한글 😀", "a\"b\\c\n끝");
        expected.put("esc\t", "\u0041tail");
        assertEquals(expected, S2JsonUtil.parse(
                "{\"\":\"\",\"plain 한글 😀\":\"a\\\"b\\\\c\\n끝\",\"esc\\t\":\"\\u0041tail\"}"));
        assertEquals("it\"s", S2JsonUtil.parse("'it\"s'", Feature.ALLOW_SINGLE_QUOTES));
        assertEquals("a\tb", S2JsonUtil.parse("\"a\tb\"", Feature.ALLOW_UNESCAPED_CONTROL_CHARS));
        assertEquals(3, assertThrows(S2JsonException.class, () -> S2JsonUtil.parse("\"ab\tc\"")).getPosition());
        assertEquals(4, assertThrows(S2JsonException.class, () -> S2JsonUtil.parse("\"abc")).getPosition());
    }

    public static final class Money {
        private final long amount;
        private final List<User> owners;

        public Money(long amount, List<User> owners) {
            this.amount = amount;
            this.owners = owners;
        }
    }

    @Test
    void immutableObjectsAreCreatedThroughTheirConstructor() {
        List<Money> list = S2JsonUtil.fromJsonList("[{\"amount\":1,\"owners\":[{\"name\":\"a\"}]},{\"amount\":2}]", Money.class);
        assertEquals(1, list.get(0).amount);
        assertEquals("a", list.get(0).owners.get(0).name);
        assertEquals(2, list.get(1).amount);
        assertNull(list.get(1).owners);
    }

    public static class Cart {
        private final List<User> items = new LinkedList<>(List.of(new User()));
        private final Map<String, Integer> counts = new TreeMap<>(Map.of("z", 9));
        private final List<String> fixed = List.of("처음 값");
        private final List<String> none = null;
    }

    /** final 목록·Map 을 바꿔 끼우면 JDK 26 이 경고하고 뒤 버전은 막으므로(JEP 500) 객체가 만든 것을 채운다 */
    @Test
    void finalCollectionsKeepTheInstanceTheObjectCreated() {
        Cart cart = S2JsonUtil.fromJson("{\"items\":[{\"name\":\"a\"}],\"counts\":{\"b\":2,\"a\":1}}", Cart.class);
        assertInstanceOf(LinkedList.class, cart.items);
        assertEquals(List.of("a"), cart.items.stream().map(user -> user.name).toList());
        assertInstanceOf(TreeMap.class, cart.counts);
        assertEquals("{a=1, b=2}", cart.counts.toString());
        assertTrue(S2JsonUtil.fromJson("{\"items\":[]}", Cart.class).items.isEmpty());

        // 바꿀 수 없는 목록이거나 가진 목록이 없거나 null 을 받으면 전과 같이 바꿔 넣는다
        Cart replaced = S2JsonUtil.fromJson("{\"fixed\":[\"b\"],\"none\":[\"c\"],\"items\":null}", Cart.class);
        assertEquals(List.of("b"), replaced.fixed);
        assertEquals(List.of("c"), replaced.none);
        assertNull(replaced.items);
    }

    public record Price(BigDecimal amount) {
    }

    public record Id(Long id) {
    }

    public record Any(Object v, Number n) {
    }

    /** 소수는 double 을 거치지 않고 적힌 값 그대로 BigDecimal·Long 이 된다. 타입이 없는 자리는 parse() 와 같은 Double */
    @Test
    void decimalsReachBigDecimalAndLongFieldsUnchanged() {
        Price price = new Price(new BigDecimal("12345678901234567.89"));
        assertEquals(price, S2JsonUtil.fromJson(S2JsonUtil.toJson(price), Price.class));
        assertEquals(new BigDecimal("10.10"), S2JsonUtil.fromJson("{\"amount\":10.10}", Price.class).amount());
        assertEquals(new BigDecimal("0.00"), S2JsonUtil.fromJson("{\"amount\":0.00}", Price.class).amount());
        assertEquals(new BigDecimal("0.0"), S2JsonUtil.fromJson("{\"amount\":0e-99999999}", Price.class).amount());
        assertEquals(List.of(new BigDecimal("1.10")), S2JsonUtil.fromJsonList("[1.10]", BigDecimal.class));
        assertEquals(9007199254740993L, S2JsonUtil.fromJson("{\"id\":9007199254740993.0}", Id.class).id());

        Any any = S2JsonUtil.fromJson("{\"v\":{\"a\":[1.10,2]},\"n\":-0.0}", Any.class);
        assertEquals(Map.of("a", List.of(1.1, 2L)), any.v());
        assertEquals(-0.0d, any.n());
        assertEquals(new BigDecimal("1.10"),
                S2JsonUtil.fromJson("{\"v\":1.10}", Any.class, Feature.USE_BIG_DECIMAL_FOR_FLOATS).v());
        assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson("{\"v\":1e400}", Any.class));
        assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson("{\"amount\":1e99999999}", Price.class));
    }

    /** 넘겨받은 트리는 바꾸지 않는다. */
    @Test
    void convertLeavesTheGivenTreeAlone() {
        Map<String, Object> tree = new HashMap<>(Map.of("v", new ArrayList<>(List.of(new BigDecimal("1.10")))));
        assertEquals(List.of(new BigDecimal("1.10")), S2JsonUtil.convert(tree, Any.class).v());
        assertEquals(List.of(new BigDecimal("1.10")), tree.get("v"));
    }

    public record Loc(Locale locale) {
    }

    @Test
    void localeIsReadFromBothNotationsAndNeverSilentlyEmpty() {
        for (Locale locale : List.of(Locale.KOREA, Locale.ROOT, new Locale("ja", "JP", "JP"), Locale.forLanguageTag("zh-Hant-TW"))) {
            assertEquals(locale, S2JsonUtil.fromJson(S2JsonUtil.toJson(new Loc(locale)), Loc.class).locale());
        }
        assertEquals(Locale.KOREA, S2JsonUtil.fromJson("{\"locale\":\"ko_KR\"}", Loc.class).locale());
        assertEquals(Locale.ROOT, S2JsonUtil.fromJson("{\"locale\":\"\"}", Loc.class).locale());
        assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson("{\"locale\":\"한국어\"}", Loc.class));
    }

    public record Numbers(float f, Date at) {
    }

    @Test
    void numbersThatDoNotFitAreRejectedAndTheLimitsAreNot() {
        assertEquals(Float.MAX_VALUE, S2JsonUtil.fromJson(S2JsonUtil.toJson(new Numbers(Float.MAX_VALUE, null)), Numbers.class).f());
        assertEquals(new Date(1), S2JsonUtil.fromJson("{\"at\":1}", Numbers.class).at());
        for (String json : List.of("{\"f\":3.5e38}", "{\"at\":12345678901234567890}", "{\"at\":1.9}")) {
            assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson(json, Numbers.class), json);
        }
    }

    public static class Picky {
        public ConcurrentHashMap<String, String> map;
        public TreeSet<String> set;
        public SortedSet<Object> mixed;
    }

    @Test
    void valueRefusedByTheCollectionIsReportedWithItsPath() {
        Map<String, String> paths = Map.of("{\"map\":{\"k\":null}}", "$.map.k", "{\"set\":[\"a\",null]}", "$.set[1]",
                "{\"mixed\":[1,\"a\"]}", "$.mixed[1]");
        paths.forEach((json, path) -> {
            String message = assertThrows(S2JsonException.class, () -> S2JsonUtil.fromJson(json, Picky.class)).getMessage();
            assertTrue(message.contains(path), message);
        });
    }

    public record Opt(Optional<String> name, OptionalInt age) {
    }

    @Test
    void missingOptionalComponentIsEmpty() {
        assertEquals(new Opt(Optional.empty(), OptionalInt.empty()), S2JsonUtil.fromJson("{}", Opt.class));
    }

    public static class Failure extends IllegalStateException {
        private static final long serialVersionUID = 1L;
        public int code = 7;

        public Failure() {
        }

        public Failure(String message) {
            super(message);
        }
    }

    public static class Pair extends java.util.AbstractMap.SimpleEntry<String, Integer> {
        private static final long serialVersionUID = 1L;
        public String memo = "m";

        public Pair() {
            super("k", 1);
        }
    }

    public static class Paid extends java.util.EventObject {
        private static final long serialVersionUID = 1L;
        public int no = 3;

        public Paid(Object source) {
            super(source);
        }
    }

    @Test
    void stateInheritedFromAJdkClassIsRejectedInsteadOfDropped() {
        // {"code":7} 처럼 문구가 빠진 JSON 을 만들지 않는다
        var e = assertThrows(S2JsonException.class, () -> S2JsonUtil.toJson(Map.of("error", new Failure("재고 없음"))));
        assertTrue(e.getMessage().contains("java.lang.Throwable") && e.getMessage().contains("$.error"), e.getMessage());
        assertThrows(S2JsonException.class, () -> S2JsonUtil.toJson(new Pair()));
        // 물려받은 필드가 transient 뿐이면 잃는 것이 없다
        assertEquals("{\"no\":3}", S2JsonUtil.toJson(new Paid("source")));
        // 읽기는 그대로: JSON 에 있는 자기 필드를 채운다
        assertEquals(9, S2JsonUtil.fromJson("{\"code\":9}", Failure.class).code);
    }
}
