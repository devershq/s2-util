package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.exception.S2PropertyAccessException;

/** {@link S2Util#getValue}·{@link S2Util#setValue} 가 어떤 메서드·필드를 고르는지. */
class S2PropertyAccessTest {

    /** 이름이 setter 모양인 속성(setNo)과 그 뒷부분만 같은 속성(no) */
    public static class Match {
        private int no = 1;
        private int setNo = 1;
        public int setCount = 1;

        public int getNo() {
            return no;
        }

        public void setNo(int no) {
            this.no = no;
        }

        public int getSetNo() {
            return setNo;
        }

        public void setSetNo(int setNo) {
            this.setNo = setNo;
        }
    }

    @Test
    void propertyNamedLikeASetterIsWritten() {
        Match match = new Match();
        assertTrue(S2Util.setValue(match, "setNo", 3));
        assertTrue(S2Util.setValue(match, "setCount", 5)); // setter 없는 필드
        assertEquals(3, match.getSetNo());
        assertEquals(1, match.getNo(), "the property 'no' must stay as it was");
        assertEquals(5, match.setCount);

        Match copy = S2Copier.from(match).to(new Match());
        assertEquals(List.of(1, 3, 5), List.of(copy.getNo(), copy.getSetNo(), copy.setCount));
    }

    public static class Contact {
        private String name;

        public void setName(String name) {
            this.name = name + "!";
        }
    }

    /** 속성 이름 대신 setter 이름을 주는 방법도 그대로 된다. */
    @Test
    void setterNameItselfStillWorks() {
        Contact contact = new Contact();
        assertTrue(S2Util.setValue(contact, "setName", "홍길동"));
        assertEquals("홍길동!", contact.name);
    }

    /** setter 의 파라미터가 필드 타입보다 넓다 */
    public static class Wide {
        private String phone;
        private List<String> tags = new ArrayList<>();
        private Long amount;
        private String chosen;

        public void setPhone(CharSequence phone) {
            this.phone = phone == null ? "none" : phone.toString().replace("-", "");
        }

        public void setTags(Collection<String> tags) {
            this.tags = new ArrayList<>(tags);
        }

        public void setAmount(Number amount) {
            this.amount = amount.longValue() * 100;
        }

        public void setChosen(Object value) {
            this.chosen = "object";
        }

        public void setChosen(CharSequence value) {
            this.chosen = "text";
        }
    }

    @Test
    void setterThatTakesAWiderTypeIsCalled() {
        Wide wide = new Wide();
        assertTrue(S2Util.setValue(wide, "phone", "010-1234-5678"));
        assertEquals("01012345678", wide.phone);
        assertTrue(S2Util.setValue(wide, "phone", null));
        assertEquals("none", wide.phone);
        assertTrue(S2Util.setValue(wide, "tags", new HashSet<>(Set.of("a"))));
        assertEquals(List.of("a"), wide.tags);
        assertTrue(S2Util.setValue(wide, "amount", 5));
        assertEquals(500L, wide.amount);
        assertFalse(S2Util.setValue(wide, "amount", "5"), "no conversion");
        // 받는 것이 여럿이면 자바의 메서드 호출처럼 가장 좁은 것
        assertTrue(S2Util.setValue(wide, "chosen", "x"));
        assertEquals("text", wide.chosen);
        assertTrue(S2Util.setValue(wide, "chosen", 1));
        assertEquals("object", wide.chosen);
    }

    /** JDK 처럼 열리지 않은 모듈의 공개 필드도 읽기와 똑같이 쓸 수 있다(이전에는 읽기만 되었다) */
    @Test
    void aPublicFieldOfAModuleThatIsNotOpenIsWritten() {
        var tokenizer = new java.io.StreamTokenizer(new java.io.StringReader(""));
        assertTrue(S2Util.setValue(tokenizer, "sval", "토큰"));
        assertTrue(S2Util.setValue(tokenizer, "nval", 1.5));
        assertEquals("토큰", tokenizer.sval);
        assertEquals(1.5, tokenizer.nval);
        assertEquals("토큰", S2Util.getValue(tokenizer, "sval"));
    }

    /** getter 없이 이름이 같은 void 메서드가 있는 필드 */
    public static class Notice {
        private boolean read = true;
        private String title = "제목";
        private String data = "내용";

        public void read() {
            read = false;
        }

        public void getData() {
            data = null;
        }

        public String title() {
            return title;
        }
    }

    public record Job(String name) {
        static int stops;

        public void stop() {
            stops++;
        }
    }

    @Test
    void readingAPropertyDoesNotRunAVoidMethodOfTheSameName() {
        Notice notice = new Notice();
        assertEquals(true, S2Util.getValue(notice, "read"));
        assertEquals("제목", S2Util.getValue(notice, "title"));
        assertEquals("내용", S2Util.getValue(notice, "data"));
        assertEquals(true, S2Copier.from(notice).to(new HashMap<String, Object>()).get("read"));
        assertTrue(notice.read, "reading must not change the object");

        assertNull(S2Util.getValue(new Job("batch"), "stop"));
        assertEquals(0, Job.stops);
    }

    /** 필드와 이름만 같고 그 필드의 접근자가 아닌 메서드들 */
    public static class Cart {
        private int total = 10;
        private boolean distinct;
        private String format = "#,###";
        private String name = "장바구니";
        private int calls;

        // 비공개 도우미
        private int total() {
            calls++;
            return -1;
        }

        private void total(int delta) {
            calls++;
            total += delta;
        }

        // 값을 바꾸고 자기 자신을 돌려주는 체이닝 메서드
        public Cart distinct() {
            calls++;
            distinct = true;
            return this;
        }

        // setter 가 아니라 다른 일을 하는 메서드
        public String format(String value) {
            calls++;
            return value + format;
        }

        public static String name() {
            return "정적";
        }

        public static void setName(String name) {
            throw new AssertionError(name);
        }
    }

    @Test
    void aMethodThatOnlySharesTheNameOfAFieldIsNotCalled() {
        Cart cart = new Cart();
        assertEquals(Integer.valueOf(10), S2Util.getValue(cart, "total"));
        assertEquals(false, S2Util.getValue(cart, "distinct"));
        assertEquals("장바구니", S2Util.getValue(cart, "name"));
        assertEquals(10, S2Copier.from(cart).to(new HashMap<String, Object>()).get("total"));

        assertTrue(S2Util.setValue(cart, "total", 5));
        assertEquals(5, cart.total, "the value itself, not 10 + 5");
        assertTrue(S2Util.setValue(cart, "format", "0.0"));
        assertEquals("0.0", cart.format);
        assertTrue(S2Util.setValue(cart, "name", "새 이름"));
        assertEquals("새 이름", cart.name);
        assertFalse(cart.distinct);
        assertEquals(0, cart.calls);
    }

    /** 이름이 필드와 같은 접근자·setter 와, 필드 없이 값을 돌려주는 메서드 */
    public static class Node {
        private final WeakReference<Node> parent;
        private String title;
        private List<String> tags;

        Node(Node parent, String title) {
            this.parent = new WeakReference<>(parent);
            this.title = title;
        }

        public Node parent() {
            return parent.get();
        }

        public Node title(String value) {
            title = "[" + value + "]";
            return this;
        }

        public void tags(List<String> value) {
            tags = List.copyOf(value);
        }

        int depth() {
            return parent.get() == null ? 0 : 1;
        }
    }

    @Test
    void accessorsNamedAfterTheFieldAreStillCalled() {
        Node root = new Node(null, "뿌리");
        Node child = new Node(root, "잎");
        assertEquals("뿌리", S2Util.getValue(child, "parent.title"));
        assertEquals(Integer.valueOf(1), S2Util.getValue(child, "depth"));
        assertTrue(S2Util.setValue(child, "title", "a"));
        assertEquals("[a]", child.title);
        // 값의 타입(ArrayList)이 아니라 필드의 타입(List)을 받는 setter
        List<String> tags = new ArrayList<>(List.of("x"));
        assertTrue(S2Util.setValue(child, "tags", tags));
        tags.clear();
        assertEquals(List.of("x"), child.tags);
    }

    public static class Team {
        protected Long id = 1L;
        private String name;
        private String memo;

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    /** Hibernate 가 만드는 프록시 모양: 이름, 비어 있는 자기 필드, 실제 엔티티를 돌려주는 초기화 객체 */
    public static class Team$HibernateProxy$Abc extends Team {
        private final Team target;

        Team$HibernateProxy$Abc(Team target) {
            this.target = target;
        }

        @Override
        public String getName() {
            return target.getName();
        }

        public Initializer getHibernateLazyInitializer() {
            return new Initializer(target);
        }
    }

    public static class Initializer {
        private final Team target;

        Initializer(Team target) {
            this.target = target;
        }

        public Team getImplementation() {
            if (target == null) {
                throw new IllegalStateException("no session");
            }
            return target;
        }
    }

    @Test
    void fieldsBehindAProxyAreReadAndWrittenOnTheRealEntity() {
        Team team = new Team();
        team.memo = "메모";
        Team proxy = new Team$HibernateProxy$Abc(team);

        assertEquals("메모", S2Util.getValue(proxy, "memo"));
        assertTrue(S2Util.setValue(proxy, "name", "개발팀"));
        assertEquals("개발팀", team.name);
        assertEquals("개발팀", S2Util.getValue(proxy, "name"));

        // 초기화할 수 없으면(세션이 닫힘) 빈 값·성공으로 넘기지 않는다. 메서드로 읽는 속성은 초기화하지 않는다
        Team detached = new Team$HibernateProxy$Abc(null);
        assertThrows(S2PropertyAccessException.class, () -> S2Util.getValue(detached, "memo"));
        assertThrows(S2PropertyAccessException.class, () -> S2Util.setValue(detached, "name", "x"));
        assertEquals((Object) 1L, S2Util.getValue(detached, "id"));
        // 엔티티에 선언되지 않은 속성은 초기화하지 못해도 없는 속성이다
        assertNull(S2Util.getValue(detached, "region"));
        assertFalse(S2Util.setValue(detached, "region", "서울"));
    }

    public static class SalesTeam extends Team {
        private String region = "서울";
    }

    /** 프록시는 선언된 타입(Team)으로 만들어지므로 하위 엔티티의 속성은 실제 엔티티에만 있다. */
    @Test
    void propertyOfASubEntityIsFoundBehindTheProxy() {
        SalesTeam team = new SalesTeam();
        Team proxy = new Team$HibernateProxy$Abc(team);
        assertEquals("서울", S2Util.getValue(proxy, "region"));
        assertTrue(S2Util.setValue(proxy, "region", "부산"));
        assertEquals("부산", team.region);
        assertNull(S2Util.getValue(proxy, "nothing"));
        assertFalse(S2Util.setValue(proxy, "nothing", 1));
    }

    @Test
    void convertsNumbersWithoutLossAndIgnoresHugeText() {
        assertEquals(new BigDecimal("0.1"), S2Util.getValue(Map.of("v", 0.1f), "v", BigDecimal.class));
        assertEquals(new BigDecimal("0.1"), S2Util.getValue(Map.of("v", 0.1d), "v", BigDecimal.class));
        assertNull(S2Util.getValue(Map.of("v", Float.NaN), "v", BigDecimal.class));
        Map<String, Object> request = Map.of("page", "9".repeat(2_000_000));
        assertEquals(1, assertTimeoutPreemptively(Duration.ofSeconds(1), () -> S2Util.getValue(request, "page", 1)));
    }

    /** toString() 이 값이 아닌 것을 글자로 바꾸면 "Optional[a]"·"[Ljava.lang.String;@1b2c" 가 화면과 DB 에 들어간다. */
    @Test
    void onlyValuesBecomeText() {
        assertEquals("a", S2Util.cast(java.util.Optional.of("a"), String.class));
        assertEquals(5, S2Util.cast(java.util.Optional.of("5"), Integer.class));
        assertNull(S2Util.cast(java.util.Optional.empty(), String.class));
        for (Object notText : List.of(new String[] { "a" }, new int[] { 1 }, List.of("a"), Map.of("k", "v"), new Object())) {
            assertNull(S2Util.cast(notText, String.class));
            assertEquals("-", S2Util.getValue(Map.of("v", notText), "v", "-"));
        }
        // toString() 을 정한 것은 값으로 본다
        for (Object text : List.of(1.5, true, 'c', Thread.State.NEW, java.time.LocalDate.of(2027, 1, 1), new StringBuilder("sb"),
                java.util.Locale.KOREA, new java.util.UUID(1, 2))) {
            assertEquals(text.toString(), S2Util.cast(text, String.class));
        }
    }

    /** "NaN" 은 모든 크기 비교가 거짓이라 요청 값이 범위 검사를 빠져나간다. */
    @Test
    void textThatIsNotAPlainNumberIsNotADouble() {
        for (String text : List.of("NaN", "Infinity", "-Infinity", "10d", "1f", "0x1p3", "1e400")) {
            assertEquals(-1.0, S2Util.getValue(Map.of("v", text), "v", -1.0), text);
            assertEquals(-1f, S2Util.getValue(Map.of("v", text), "v", -1f), text);
            assertNull(S2Util.cast(text, Double.class), text);
        }
        assertNull(S2Util.cast(1e300, Float.class));
        assertNull(S2Util.cast("1e39", Float.class));
        assertEquals(1.5, S2Util.cast(" 1.5 ", Double.class));
        assertEquals(-0.0, S2Util.cast("-0.0", Double.class));
        assertEquals(-1200.0, S2Util.cast("-1.2e3", Double.class));
        assertEquals(0.1f, S2Util.cast("0.1", Float.class));
        // 이미 숫자인 NaN·무한대는 그대로
        assertEquals(Double.NaN, S2Util.cast(Float.NaN, Double.class));
        assertEquals(Float.POSITIVE_INFINITY, S2Util.cast(Double.POSITIVE_INFINITY, Float.class));
    }

    /** 읽을 때 실패하는 목록·Map(세션이 닫힌 지연 로딩 컬렉션 등) */
    private static final class Broken {
        static final List<String> LIST = new java.util.AbstractList<>() {
            @Override
            public String get(int index) {
                throw new IllegalStateException("no session");
            }

            @Override
            public String set(int index, String element) {
                throw new IllegalStateException("no session");
            }

            @Override
            public int size() {
                throw new IllegalStateException("no session");
            }
        };

        static final Map<String, Object> KEYS_ONLY = new java.util.AbstractMap<>() {
            @Override
            public boolean containsKey(Object key) {
                return "a".equals(key);
            }

            @Override
            public Object get(Object key) {
                return "a".equals(key) ? 1 : null;
            }

            @Override
            public Set<Entry<String, Object>> entrySet() {
                throw new UnsupportedOperationException();
            }
        };
    }

    public enum Grade {
        GOLD, SILVER
    }

    public static class Line {
        public Integer qty;
        public List<String> tags = new ArrayList<>(List.of("t"));
        public Map<String, String> memo = new HashMap<>(Map.of("k", "v"));

        public Line(Integer qty) {
            this.qty = qty;
        }
    }

    public static class Shelf {
        public Map<String, Line> byCode = new HashMap<>(Map.of("A1", new Line(8), "a.b", new Line(9), "한 글", new Line(10)));
        public Map<String, String> settings = new HashMap<>(Map.of("mail.host", "h", "mail", "m"));
        public Map<Integer, Line> byNo = new HashMap<>(Map.of(10, new Line(12)));
        public Map<Grade, Line> byGrade = new HashMap<>(Map.of(Grade.GOLD, new Line(13)));
        public Map<String, Map<String, Line>> deep = new HashMap<>(Map.of("A", new HashMap<>(Map.of("B", new Line(14)))));
        public List<Map<String, Line>> rows = new ArrayList<>(List.of(new HashMap<>(Map.of("R", new Line(15)))));
        public Optional<Map<String, Line>> maybe = Optional.of(byCode);
        public List<Line> items = new ArrayList<>(List.of(new Line(1)));
        public Line one = new Line(5);

        public Map<String, Line> getBroken() {
            throw new IllegalStateException("no session");
        }
    }

    /** Spring 이 폼 이름 {@code byCode[A1].qty}·{@code settings[mail.host]} 를 바인딩하는 자리와 같다. 이전에는 번호만 읽어 늘 null 이었다. */
    @Test
    void mapKeysInBrackets() {
        Shelf shelf = new Shelf();
        Map.of("byCode[A1].qty", 8, "byCode['A1'].qty", 8, "byCode[\"A1\"].qty", 8, "byCode[a.b].qty", 9, "byCode[한 글].qty", 10,
                "byNo[10].qty", 12, "byGrade[GOLD].qty", 13, "deep[A][B].qty", 14, "rows[0][R].qty", 15, "maybe[A1].qty", 8)
                .forEach((path, expected) -> {
                    assertEquals(expected, (Object) S2Util.getValue(shelf, path), path);
                    assertTrue(S2Util.setValue(shelf, path, 77), path);
                    assertEquals(77, (Object) S2Util.getValue(shelf, path), path);
                    assertTrue(S2Util.setValue(shelf, path, expected), path);
                });
        assertEquals("h", S2Util.getValue(shelf, "settings[mail.host]"));
        assertEquals("v", S2Util.getValue(shelf, "byCode[A1].memo[k]"));
        assertEquals("t", S2Util.getValue(shelf, "byCode[A1].tags[0]"));
        assertEquals((Object) 8, S2Util.getValue(shelf.byCode, "[A1].qty"));
        assertEquals((Object) 8, S2Util.getValue(Map.of("shelf", shelf), "shelf.byCode[A1].qty"));

        assertTrue(S2Util.setValue(shelf, "settings[mail.host]", "new"));
        assertTrue(S2Util.setValue(shelf, "settings[added]", "x"));
        assertEquals(Map.of("mail.host", "new", "mail", "m", "added", "x"), shelf.settings);

        // 없는 키, 그리고 Map 이 아닌 것에 적은 글자는 없는 값이다
        for (String path : List.of("byCode[none].qty", "byCode[].qty", "items[x].qty", "one[qty]", "settings[mail", "deep[A]x[B]", "deep[A][]")) {
            assertNull(S2Util.getValue(shelf, path), path);
            assertFalse(S2Util.setValue(shelf, path, 1), path);
        }
        // 요청에서 온 긴 이름도 한 번만 훑는다
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (String piece : List.of("[A]", "[", "a[A].", "one.")) {
                assertNull(S2Util.getValue(shelf, "deep[A]" + piece.repeat(300_000) + "x"), piece);
                assertNull(S2Util.getValue(Map.of("A", shelf), piece.repeat(300_000) + "x"), piece);
            }
        });
        var e = assertThrows(S2PropertyAccessException.class, () -> S2Util.getValue(shelf, "broken[A1]"));
        assertEquals("broken[A1]", e.getPropertyPath());
    }

    /** 열 이름처럼 괄호가 든 글자를 키로 쓰는 Map 은 그 키 그대로 읽고 쓴다. */
    @Test
    void literalKeysWithBracketsComeFirst() {
        Map<String, Object> row = new HashMap<>(Map.of("금액", 3, "금액[원]", 5, "단가[A.B]", 7, "code[A1]", Map.of("qty", 8)));
        assertEquals((Object) 5, S2Util.getValue(row, "금액[원]"));
        assertEquals((Object) 7, S2Util.getValue(row, "단가[A.B]"));
        assertEquals((Object) 8, S2Util.getValue(row, "code[A1].qty"));
        assertTrue(S2Util.setValue(row, "금액[원]", 6));
        assertTrue(S2Util.setValue(row, "금액[$]", 9));
        assertEquals(Map.of("금액", 3, "금액[원]", 6, "금액[$]", 9, "단가[A.B]", 7, "code[A1]", Map.of("qty", 8)), row);
    }

    /** 이름 전체가 괄호인 것({@code [0]})도 {@code [0].qty} 와 같은 자리다. 이전에는 목록·배열에서 null 이었다. */
    @Test
    void aBracketAloneReadsTheTargetItself() {
        List<String> list = new ArrayList<>(List.of("a", "b"));
        String[] array = { "a", "b" };
        Map<String, String> map = new HashMap<>(Map.of("0", "a", "k", "b"));
        assertEquals("b", S2Util.getValue(list, "[1]"));
        assertEquals("b", S2Util.getValue(array, "[1]"));
        assertEquals("ab", S2Util.<Object, String, String>getValue(map, "[0]") + S2Util.getValue(map, "[k]"));
        for (Object target : List.of(list, array, map)) {
            assertTrue(S2Util.setValue(target, "[0]", "z"));
        }
        assertTrue(S2Util.setValue(map, "[k]", "y"));
        assertEquals(List.of("z", "b"), list);
        assertEquals("z", array[0]);
        assertEquals(Map.of("0", "z", "k", "y"), map);
    }

    /** 글자 키를 새로 넣으면 같은 번호가 둘이 되고, 꺼내 쓰는 쪽에서 ClassCastException 이 난다. */
    @Test
    void writingReplacesTheEntryOfANumberOrEnumKey() {
        Shelf shelf = new Shelf();
        Line line = new Line(99);
        for (String path : List.of("byNo[10]", "byNo.10", "byGrade[GOLD]", "byGrade.GOLD")) {
            assertTrue(S2Util.setValue(shelf, path, line), path);
            assertEquals(line, S2Util.getValue(shelf, path), path);
        }
        assertEquals(Map.of(10, line), shelf.byNo);
        assertEquals(Map.of(Grade.GOLD, line), shelf.byGrade);
    }

    @Test
    void failureOfACollectionIsNotTakenForAnEmptyValue() {
        Map<String, Object> order = Map.of("tags", Broken.LIST);
        for (String path : List.of("tags[0]", "tags.size")) {
            var e = assertThrows(S2PropertyAccessException.class, () -> S2Util.getValue(order, path, "기본값"), path);
            assertEquals(path, e.getPropertyPath());
            assertEquals("no session", e.getCause().getMessage());
        }
        assertThrows(S2PropertyAccessException.class, () -> S2Util.setValue(order, "tags[0]", "x"));

        // 받지 않는 것은 실패가 아니다
        assertFalse(S2Util.setValue(List.of("a"), "0", "x"));
        assertFalse(S2Util.setValue(new ArrayList<>(List.of("a")), "3", "x"));
        assertEquals((Object) 1, S2Util.getValue(Broken.KEYS_ONLY, "a"));
        assertEquals("없음", S2Util.getValue(Broken.KEYS_ONLY, "b", "없음"));
    }

    public static class Address {
        public String getZip() {
            throw new IllegalStateException("read");
        }

        public void setZip(String zip) {
            throw new IllegalStateException("write");
        }

        public Address getInner() {
            throw new IllegalStateException("inner");
        }
    }

    @Test
    void failureNamesTheWholePath() {
        Map<String, Object> user = Map.of("address", new Address());
        for (String path : List.of("address.zip", "address.inner.zip")) {
            assertEquals(path, assertThrows(S2PropertyAccessException.class, () -> S2Util.getValue(user, path)).getPropertyPath());
            assertEquals(path, assertThrows(S2PropertyAccessException.class, () -> S2Util.setValue(user, path, "1")).getPropertyPath());
        }
    }

    public static class Basket {
        final String used;

        public Basket(Collection<String> items) {
            used = "collection";
        }

        public Basket(List<String> items) {
            used = "list";
        }

        public Basket(int count, Number price) {
            used = count + ":" + price;
        }

        private Basket(String hidden) {
            used = "hidden";
        }
    }

    @Test
    void constructorThatTakesAWiderTypeIsFound() {
        assertEquals("list", S2Util.createInstance(Basket.class, new ArrayList<>()).used);
        assertEquals("collection", S2Util.createInstance(Basket.class, new HashSet<>()).used);
        assertEquals("list", S2Util.createInstance(Basket.class, (Object) null).used);
        assertEquals("1:2", S2Util.createInstance(Basket.class, 1, 2L).used);
        assertNull(S2Util.createInstance(Basket.class, null, 2L), "int does not take null");
        assertNull(S2Util.createInstance(Basket.class, "x"), "not public");
    }

    /** 요청 헤더(Accept-Language)로 온 긴 로케일이 파일을 수천 번 찾게 하지 않는다. */
    @Test
    void longLocaleVariantDoesNotCauseThousandsOfLookups() {
        StringBuilder tag = new StringBuilder("en-US");
        for (int i = 0; i < 1500; i++) {
            tag.append('-').append(1000 + i);
        }
        var locale = java.util.Locale.forLanguageTag(tag.toString());
        assertTrue(locale.getVariant().length() > 7000);

        var lookups = new java.util.concurrent.atomic.AtomicInteger();
        ClassLoader counting = new ClassLoader(getClass().getClassLoader()) {
            @Override
            public java.net.URL getResource(String name) {
                lookups.incrementAndGet();
                return super.getResource(name);
            }
        };
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        thread.setContextClassLoader(counting);
        try {
            S2Cache.ResourceBundleResolver.resolve("no.such.bundle", locale);
        } finally {
            thread.setContextClassLoader(original);
        }
        assertTrue(lookups.get() < 50, "lookups=" + lookups.get());
    }
}
