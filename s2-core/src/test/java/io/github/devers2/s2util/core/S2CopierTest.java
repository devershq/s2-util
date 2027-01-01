package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.exception.S2PropertyAccessException;
import io.github.devers2.s2util.exception.S2RuntimeException;
import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;
import io.github.devers2.s2util.log.S2LoggerFactory;

/**
 * S2Copier 시험: 상속 필드, 빈 값 유지, 깊은 복사(JDK 값 타입·배열·Date·정렬 컬렉션·protected 생성자).
 */
class S2CopierTest {

    public static class Base {
        private Long id;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }
    }

    public static class Dto extends Base {
        public static String SHARED = "static";
        private String name;
        private String memo;
        private List<String> tags;
        private LocalDate birth;
        private BigDecimal amount;
        private int[] scores;
        private Date created;
        private TreeSet<String> sorted;
        private TreeMap<String, Integer> ranking;
        private Child child;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getMemo() {
            return memo;
        }

        public void setMemo(String memo) {
            this.memo = memo;
        }

        public List<String> getTags() {
            return tags;
        }

        public void setTags(List<String> tags) {
            this.tags = tags;
        }

        public LocalDate getBirth() {
            return birth;
        }

        public void setBirth(LocalDate birth) {
            this.birth = birth;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }

        public int[] getScores() {
            return scores;
        }

        public void setScores(int[] scores) {
            this.scores = scores;
        }

        public Date getCreated() {
            return created;
        }

        public void setCreated(Date created) {
            this.created = created;
        }

        public TreeSet<String> getSorted() {
            return sorted;
        }

        public void setSorted(TreeSet<String> sorted) {
            this.sorted = sorted;
        }

        public TreeMap<String, Integer> getRanking() {
            return ranking;
        }

        public void setRanking(TreeMap<String, Integer> ranking) {
            this.ranking = ranking;
        }

        public Child getChild() {
            return child;
        }

        public void setChild(Child child) {
            this.child = child;
        }
    }

    /** JPA 엔티티처럼 protected 기본 생성자만 있는 클래스 */
    public static class Child {
        private String value;

        protected Child() {
        }

        Child(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }
    }

    private static Dto sample() {
        Dto d = new Dto();
        d.setId(7L);
        d.setName("n");
        d.setMemo("");
        d.setTags(new ArrayList<>());
        d.setBirth(LocalDate.of(2000, 1, 2));
        d.setAmount(new BigDecimal("12.50"));
        d.setScores(new int[] { 1, 2 });
        d.setCreated(new Date(1_000L));
        TreeSet<String> sorted = new TreeSet<>(Comparator.reverseOrder());
        sorted.add("a");
        sorted.add("b");
        d.setSorted(sorted);
        TreeMap<String, Integer> ranking = new TreeMap<>(Comparator.reverseOrder());
        ranking.put("x", 1);
        ranking.put("y", 2);
        d.setRanking(ranking);
        d.setChild(new Child("c"));
        return d;
    }

    @Test
    void copiesInheritedFieldsAndKeepsEmptyValues() {
        Dto copy = S2Copier.from(sample()).to(Dto.class);

        assertEquals(7L, copy.getId());
        assertEquals("", copy.getMemo());
        assertEquals(List.of(), copy.getTags());
        assertEquals("n", copy.getName());
    }

    @Test
    void mapTargetIncludesInheritedFieldsButNotStaticOnes() {
        Map<String, Object> map = S2Copier.from(sample()).to(new HashMap<>());

        assertEquals(7L, map.get("id"));
        assertEquals("", map.get("memo"));
        assertFalse(map.containsKey("SHARED"));
    }

    @Test
    void deepCopyKeepsJdkValueTypesAndCopiesMutableOnes() {
        Dto source = sample();
        Dto copy = S2Copier.from(source).deep().to(Dto.class);

        assertEquals(LocalDate.of(2000, 1, 2), copy.getBirth());
        assertEquals(new BigDecimal("12.50"), copy.getAmount());

        assertNotSame(source.getScores(), copy.getScores());
        assertArrayEquals(new int[] { 1, 2 }, copy.getScores());

        assertNotSame(source.getCreated(), copy.getCreated());
        assertEquals(source.getCreated(), copy.getCreated());

        assertNotSame(source.getChild(), copy.getChild());
        assertEquals("c", copy.getChild().getValue());
    }

    @Test
    void deepCopyKeepsSortedCollectionsSorted() {
        Dto copy = S2Copier.from(sample()).deep().to(Dto.class);

        assertInstanceOf(TreeSet.class, copy.getSorted());
        assertEquals(List.of("b", "a"), new ArrayList<>(copy.getSorted()));
        assertEquals(List.of("y", "x"), new ArrayList<>(copy.getRanking().keySet()));
    }

    @Test
    void shallowCopySharesReferences() {
        Dto source = sample();
        Dto copy = S2Copier.from(source).to(Dto.class);

        assertSame(source.getScores(), copy.getScores());
        assertSame(source.getChild(), copy.getChild());
    }

    @Test
    void copiesFromMapSource() {
        Map<String, Object> source = new HashMap<>();
        source.put("name", "m");
        source.put("memo", "");

        Dto dto = S2Copier.from(source).to(Dto.class);
        Map<String, Object> map = S2Copier.from(source).to(new HashMap<>());

        assertEquals("m", dto.getName());
        assertEquals("", dto.getMemo());
        assertEquals(source, map);
        assertTrue(map.containsKey("memo"));
    }

    public static class Entity {
        public Long id = 7L;
        public String name = "old";
        public String createdBy = "admin";
    }

    public static class NameDto {
        public String name = "new";
    }

    @Test
    void propertiesMissingFromSourceAreLeftUntouched() {
        // 일부 필드만 가진 DTO·Map 으로 엔티티를 갱신해도 원본에 없는 id·createdBy 는 그대로(이전에는 null 로 지워짐)
        Entity entity = new Entity();
        S2Copier.from(new NameDto()).to(entity);
        assertEquals(7L, entity.id);
        assertEquals("new", entity.name);
        assertEquals("admin", entity.createdBy);

        Entity fromMap = new Entity();
        S2Copier.from(new HashMap<>(Map.of("name", "m"))).to(fromMap);
        assertEquals(7L, fromMap.id);
        assertEquals("admin", fromMap.createdBy);

        // 원본에 있지만 null 인 속성은 이전처럼 null 로 복사(ignoreNulls 로 막음)
        NameDto nullName = new NameDto();
        nullName.name = null;
        Entity target = new Entity();
        S2Copier.from(nullName).to(target);
        assertEquals(null, target.name);
    }

    public static class Holder {
        public java.util.concurrent.ConcurrentHashMap<String, Integer> chm = new java.util.concurrent.ConcurrentHashMap<>(Map.of("a", 1));
        public java.util.concurrent.CopyOnWriteArrayList<String> cow = new java.util.concurrent.CopyOnWriteArrayList<>(List.of("x"));
        public java.util.EnumMap<java.time.DayOfWeek, String> enumMap = new java.util.EnumMap<>(Map.of(java.time.DayOfWeek.MONDAY, "m"));
        public java.util.EnumSet<java.time.DayOfWeek> enumSet = java.util.EnumSet.of(java.time.DayOfWeek.FRIDAY);
        public java.util.ArrayDeque<String> deque = new java.util.ArrayDeque<>(List.of("q"));
        public java.util.PriorityQueue<Integer> reversed = new java.util.PriorityQueue<>(Comparator.reverseOrder());
        public List<String> immutable = List.of("i");
    }

    @Test
    void deepCopyKeepsCollectionKinds() {
        Holder original = new Holder();
        original.reversed.addAll(List.of(1, 3, 2));
        Holder copy = S2Copier.from(original).deep().to(Holder.class);
        // 같은 종류의 새 컬렉션(이전에는 타입이 맞지 않아 필드가 통째로 빠지거나 ArrayDeque 는 공유됨)
        assertInstanceOf(java.util.concurrent.ConcurrentHashMap.class, copy.chm);
        assertNotSame(original.chm, copy.chm);
        assertEquals(original.chm, copy.chm);
        assertInstanceOf(java.util.concurrent.CopyOnWriteArrayList.class, copy.cow);
        assertEquals(original.enumMap, copy.enumMap);
        assertNotSame(original.enumMap, copy.enumMap);
        assertEquals(original.enumSet, copy.enumSet);
        assertNotSame(original.deque, copy.deque);
        assertEquals(List.of("q"), new ArrayList<>(copy.deque));
        assertEquals(3, copy.reversed.peek()); // 정렬 기준 유지
        assertEquals(List.of("i"), copy.immutable); // 만들 수 없는 불변 컬렉션은 ArrayList 로
    }

    public record Person(String name, int age, Long id) {
    }

    public static class PersonSource {
        public String name = "kim";
        public String age = "30"; // 문자열 → int 변환
    }

    public static class Typed {
        public int age;
    }

    @Test
    void recordsConversionAndDepthLimit() {
        // 레코드는 정식 생성자로 만든다(없는 구성요소는 null·0)
        Person p = S2Copier.from(new PersonSource()).to(Person.class);
        assertEquals(new Person("kim", 30, null), p);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> S2Copier.from(new PersonSource()).to(new Person("a", 1, 1L)));
        // 타입이 달라도 변환할 수 있으면 복사("30" → int)
        assertEquals(30, S2Copier.from(new PersonSource()).to(Typed.class).age);
        // 깊이 초과는 필드를 건너뛰지 않고 알린다(가이드 3-5)
        Node head = new Node();
        Node cur = head;
        for (int i = 0; i < 400; i++) {
            cur.next = new Node();
            cur = cur.next;
        }
        int copied = 0;
        for (Node node = S2Copier.from(head).deep().to(Node.class); node != null; node = node.next) {
            copied++;
        }
        assertEquals(401, copied);
        for (int i = 0; i < 200; i++) {
            cur.next = new Node();
            cur = cur.next;
        }
        var e = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> S2Copier.from(head).deep().to(Node.class));
        assertTrue(e.getMessage().contains("Maximum deep copy depth exceeded"), e.getMessage());
    }

    @Test
    void instantiationFailureIsReportedLikeCreateInstance() {
        // 같은 실패를 S2Util.createInstance 는 S2RuntimeException 으로 알린다 — 한쪽만 RuntimeException 이면 함께 잡을 수 없다
        for (var type : List.of(NoDefaultConstructor.class, ThrowingConstructor.class, ThrowingRecord.class)) {
            var e = assertThrows(S2RuntimeException.class, () -> S2Copier.from(new PersonSource()).to(type));
            assertTrue(e.getMessage().contains(type.getName()), e.getMessage());
            assertTrue(e.getCause() != null, "원인 예외를 남긴다: " + type);
        }
        assertThrows(S2RuntimeException.class, () -> S2Util.createInstance(ThrowingConstructor.class));
    }

    public static class NoDefaultConstructor {
        public NoDefaultConstructor(String name) {
        }
    }

    public static class ThrowingConstructor {
        public ThrowingConstructor() {
            throw new IllegalStateException("constructor");
        }
    }

    public record ThrowingRecord(String name) {
        public ThrowingRecord {
            if (name != null) {
                throw new IllegalStateException("record");
            }
        }
    }

    public static class Node {
        public Node next;
    }

    /** getter 가 아닌 메서드가 원본을 바꾸는 엔티티 */
    public static class Order {
        public String status = "NEW";
        private String code = "A1";

        public boolean cancel() {
            status = "CANCELED";
            return true;
        }

        public Order approve() {
            status = "APPROVED";
            return this;
        }

        public String fullName() {
            return "홍길동";
        }

        // 필드가 있는 접근자
        public String code() {
            return "[" + code + "]";
        }

        public boolean isPaid() {
            return true;
        }
    }

    public static class OrderView {
        public String status;
        public boolean cancel;
        public String approve;
        public String fullName;
        public String code;
        public boolean paid;
    }

    public record OrderRow(String status, boolean cancel, String fullName) {
    }

    @Test
    void methodsThatAreNotGettersAreCalledOnlyWhenMapped() {
        Order order = new Order();
        OrderView view = S2Copier.from(order).to(OrderView.class);
        assertEquals("NEW", order.status, "copying must not run cancel() or approve()");
        assertEquals("NEW", view.status);
        assertFalse(view.cancel);
        assertNull(view.approve);
        assertNull(view.fullName);
        assertEquals("[A1]", view.code);
        assertTrue(view.paid);

        // 이름을 적으면 부른다
        assertEquals("홍길동", S2Copier.from(order).map("fullName", "fullName").to(OrderView.class).fullName);
        assertEquals("홍길동", S2Copier.from(order).map("fullName", "name").to(new HashMap<String, Object>()).get("name"));
        // 레코드를 만들 때도 같다
        assertEquals(new OrderRow("NEW", false, "홍길동"),
                S2Copier.from(order).map("fullName", "fullName").to(OrderRow.class));
        assertEquals("NEW", order.status);
    }

    public static class Post {
        public boolean publish() {
            throw new AssertionError("publish() must not run");
        }

        public boolean archive() {
            throw new AssertionError("archive() must not run");
        }
    }

    public static class PostView {
        public boolean publish;
        public boolean archive;
    }

    @Test
    void aMethodThatWasNotCalledIsReportedOnce() throws Exception {
        List<String> warnings = warningsOf(() -> {
            for (int i = 0; i < 3; i++) {
                S2Copier.from(new Post()).exclude("archive").to(PostView.class);
            }
        });
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("publish") && warnings.get(0).contains("map("), warnings.toString());
    }

    /** 실행하는 동안 남은 WARN 로그 */
    private static List<String> warningsOf(Runnable action) throws Exception {
        List<String> warnings = new ArrayList<>();
        var field = S2LogManager.class.getDeclaredField("factory");
        field.setAccessible(true);
        var original = (S2LoggerFactory) field.get(null);
        S2LogManager.setLoggerFactory(name -> new S2Logger() {
            @Override
            public void log(String level, String message, Object[] args) {
                if ("WARN".equals(level)) {
                    warnings.add(message + java.util.Arrays.toString(args));
                }
            }

            @Override
            public boolean isDebugEnabled() {
                return false;
            }

            @Override
            public boolean isInfoEnabled() {
                return false;
            }

            @Override
            public boolean isWarnEnabled() {
                return true;
            }

            @Override
            public boolean isErrorEnabled() {
                return true;
            }
        });
        try {
            action.run();
        } finally {
            S2LogManager.setLoggerFactory(original);
        }
        return warnings;
    }

    public record FullName(String first, String last) {
        public String fullName() {
            return first + " " + last;
        }
    }

    @Retention(RetentionPolicy.RUNTIME)
    public @interface Sheet {
        String code() default "";

        String fullName() default "";
    }

    @Sheet(code = "S1", fullName = "주문서")
    public static class Annotated {
    }

    @Test
    void methodsOfRecordsAndAnnotationsAreProperties() {
        assertEquals("길동 홍", S2Copier.from(new FullName("길동", "홍")).to(OrderView.class).fullName);
        OrderView view = S2Copier.from(Annotated.class.getAnnotation(Sheet.class)).to(OrderView.class);
        assertEquals("S1", view.code);
        assertEquals("주문서", view.fullName);
    }

    @Test
    void mapTargetReceivesPathsAndSeveralKeysOfOneSource() {
        Map<String, Object> source = new HashMap<>();
        source.put("name", "kim");
        source.put("address", Map.of("city", "Seoul"));
        Map<String, Object> copied = S2Copier.from(source)
                .map("name", "n1").map("name", "n2").map("address.city", "city").map("typo", "x")
                .to(new HashMap<String, Object>());
        assertEquals(Map.of("n1", "kim", "n2", "kim", "city", "Seoul", "address", Map.of("city", "Seoul")), copied);
        // exclude 는 대상 이름 — 매핑한 키도 뺀다
        assertFalse(S2Copier.from(source).map("name", "n1").exclude("n1").to(new HashMap<String, Object>()).containsKey("n1"));
    }

    public static class LinkedParent {
        public String name;
        public LinkedParent self;
        public List<LinkedChild> children = new ArrayList<>();
    }

    public static class LinkedChild {
        public LinkedParent parent;
    }

    public static class LinkedDto {
        public List<LinkedChild> children;
    }

    @Test
    void deepCopyPointsBackReferencesAtTheTarget() {
        LinkedParent source = new LinkedParent();
        source.name = "p";
        source.self = source;
        LinkedChild child = new LinkedChild();
        child.parent = source;
        source.children.add(child);

        LinkedParent copied = S2Copier.from(source).deep().to(new LinkedParent());
        assertSame(copied, copied.self);
        assertNotSame(child, copied.children.get(0));
        assertSame(copied, copied.children.get(0).parent);

        // 대상이 다른 타입이면 parent 자리에 넣을 수 없으므로 원본 타입의 복사본을 가리킨다
        LinkedParent parentCopy = S2Copier.from(source).deep().to(LinkedDto.class).children.get(0).parent;
        assertNotSame(source, parentCopy);
        assertEquals("p", parentCopy.name);
        assertSame(parentCopy, parentCopy.children.get(0).parent);
    }

    /** 필드는 문자열인데 getter 만 Optional 로 감싼 속성 */
    public static class Profile {
        public String nickname;
        public Long score;
        public Profile inner;

        public java.util.Optional<String> getNickname() {
            return java.util.Optional.ofNullable(nickname);
        }

        public java.util.Optional<Long> getScore() {
            return java.util.Optional.ofNullable(score);
        }
    }

    public static class ProfileDto {
        public String nickname = "이전";
        public int score = -1;
        public java.util.Optional<String> wrapped;
        public Object any;
    }

    public record ProfileRecord(String nickname, int score) {
    }

    @Test
    void optionalPropertyIsCopiedAsTheValueInside() {
        Profile source = new Profile();
        source.nickname = "neo";
        source.score = 7L;
        ProfileDto dto = S2Copier.from(source).map("nickname", "wrapped").map("nickname", "any").to(ProfileDto.class);
        assertEquals("neo", dto.nickname);
        assertEquals(7, dto.score);
        // Optional 을 담을 수 있는 자리에는 그대로
        assertEquals(java.util.Optional.of("neo"), dto.wrapped);
        assertEquals(java.util.Optional.of("neo"), dto.any);
        assertEquals(new ProfileRecord("neo", 7), S2Copier.from(source).to(ProfileRecord.class));

        // 깊은 복사한 안쪽 객체에서도 빠지지 않는다
        Profile outer = new Profile();
        outer.inner = source;
        Profile copied = S2Copier.from(outer).deep().to(Profile.class);
        assertNotSame(source, copied.inner);
        assertEquals("neo", copied.inner.nickname);
        assertEquals(7L, copied.inner.score);

        // 비었으면 null 과 같다
        assertNull(S2Copier.from(new Profile()).to(new ProfileDto()).nickname);
        assertEquals("이전", S2Copier.from(new Profile()).ignoreNulls().to(new ProfileDto()).nickname);
    }

    @Test
    void arrayOrObjectIsNotCopiedAsItsDebugText() {
        // HttpServletRequest.getParameterMap() 은 값이 모두 String[]
        ProfileDto dto = S2Copier.from(Map.of("nickname", new String[] { "neo" })).to(new ProfileDto());
        assertEquals("이전", dto.nickname);
        assertEquals("이전", S2Copier.from(Map.of("nickname", List.of("neo"))).to(new ProfileDto()).nickname);
        assertEquals("이전", S2Copier.from(Map.of("nickname", new Child())).to(new ProfileDto()).nickname);
        assertEquals("2027-01-01", S2Copier.from(Map.of("nickname", LocalDate.of(2027, 1, 1))).to(new ProfileDto()).nickname);
    }

    @Test
    void onlyAnObjectWithPropertiesIsASource() {
        // 목록·배열·문자열을 그대로 넣으면 모든 칸이 빈 객체가 조용히 나온다
        for (Object source : new Object[] { List.of(new PersonSource()), new PersonSource[] { new PersonSource() }, "kim", new int[0] }) {
            var e = assertThrows(IllegalArgumentException.class, () -> S2Copier.from(source));
            assertTrue(e.getMessage().contains("one by one"), e.getMessage());
        }
        // 조회 결과(Optional)는 안의 값을 복사하고, 비었으면 null 과 같이 거부한다
        assertEquals(30, S2Copier.from(java.util.Optional.of(new PersonSource())).to(Typed.class).age);
        assertThrows(IllegalArgumentException.class, () -> S2Copier.from(java.util.Optional.empty()));
    }

    public static class Identified<T> {
        public T id;
    }

    public static class Numbered<K> extends Identified<K> {
        public String name;
    }

    public static class Member extends Numbered<Long> {
    }

    public static class MemberForm {
        public String id = "12";
        public String name = "kim";
    }

    @Test
    void aTypeVariableFieldTakesTheTypeTheSubclassChose() {
        MemberForm form = new MemberForm();
        Long id = S2Copier.from(form).to(Member.class).id; // 문자열이 그대로 들어가면 여기서 ClassCastException
        assertEquals(12L, id);
        assertEquals("12", S2Copier.from(form).to(new Identified<Object>()).id);
        form.id = "abc";
        Member kept = new Member();
        kept.id = 7L;
        assertEquals(7L, S2Copier.from(form).to(kept).id);
    }

    public static class Cart {
        private final List<Object> items = new ArrayList<>();
        private final Map<String, Integer> counts = new HashMap<>();

        public List<Object> getItems() {
            return java.util.Collections.unmodifiableList(items);
        }

        public Map<String, Integer> getCounts() {
            return counts;
        }
    }

    public static class CartDto {
        public final List<String> items = new ArrayList<>();
        public final Map<String, Integer> counts = new HashMap<>();
    }

    @Test
    void finalCollectionsOfANewObjectAreFilled() {
        Cart cart = new Cart();
        cart.items.add("사과");
        cart.counts.put("사과", 2);
        for (var copier : List.of(S2Copier.from(cart), S2Copier.from(cart).deep())) {
            assertEquals(List.of("사과"), copier.to(Cart.class).getItems());
            CartDto dto = copier.to(CartDto.class);
            assertEquals(List.of("사과"), dto.items);
            assertEquals(Map.of("사과", 2), dto.counts);
        }
        // 이미 있는 대상의 목록은 바꾸지 않는다(관리 중인 엔티티의 목록을 비우면 행이 지워질 수 있다)
        CartDto existing = new CartDto();
        existing.items.add("배");
        assertEquals(List.of("배"), S2Copier.from(cart).to(existing).items);
        // 선언한 요소 타입과 다른 값은 넣지 않는다
        cart.items.add(3);
        CartDto mixed = S2Copier.from(cart).to(CartDto.class);
        assertEquals(List.of(), mixed.items);
        assertEquals(Map.of("사과", 2), mixed.counts);
    }

    public static class Login {
        public String userId = "neo";
        public String password = "secret";
        public String createdBy = "admin";
        public Child child = new Child();
    }

    public static class LoginRow {
        public String id;
        public String password;
        public String city = "대전";
        public Child child;
    }

    @Test
    void aMisspelledNameIsReported() throws Exception {
        List<String> warnings = warningsOf(() -> {
            for (int i = 0; i < 2; i++) {
                assertEquals("secret", S2Copier.from(new Login()).exclude("passwrod").to(LoginRow.class).password);
                // 없는 원본 경로는 대상의 값을 null 로 지우지 않는다
                assertEquals("대전", S2Copier.from(new Login()).map("adress.city", "city").to(LoginRow.class).city);
                S2Copier.from(new Login()).map("userId", "idd").to(LoginRow.class);
                S2Copier.from(new Login()).deepOnly("child.name").to(LoginRow.class);
                // 여러 타입에 같이 쓰는 제외 목록에는 이 타입에 없는 이름도 있다
                S2Copier.from(new Login()).exclude("createdAt", "phone").to(LoginRow.class);
            }
        });
        assertEquals(4, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("passwrod") && warnings.get(0).contains("password\""), warnings.toString());
        assertTrue(warnings.get(1).contains("adress.city"), warnings.toString());
        assertTrue(warnings.get(2).contains("idd") && warnings.get(2).contains("\"id\"") == false, warnings.toString());
        assertTrue(warnings.get(3).contains("child.name"), warnings.toString());
    }

    @Test
    void theLaterSettingWins() {
        Login login = new Login();
        // deepOnly 는 앞의 deep 을, map 은 앞의 exclude 를 대신한다
        LoginRow row = S2Copier.from(login).deep().deepOnly("password").exclude("id").map("userId", "id").to(LoginRow.class);
        assertSame(login.child, row.child);
        assertEquals("neo", row.id);
        assertNull(S2Copier.from(login).map("userId", "id").exclude("id").to(LoginRow.class).id);
        // deepOnly 의 이름은 원본과 대상 어느 쪽이든 된다
        assertNotSame(login.child, S2Copier.from(login).map("child", "first").deepOnly("first").to(new HashMap<String, Object>()).get("first"));
        // Map 에는 매핑한 값이 같은 이름의 원본 속성보다 우선한다(속성 순서와 상관없이)
        assertEquals("neo", S2Copier.from(login).map("userId", "password").to(new HashMap<String, Object>()).get("password"));
        assertEquals("secret", S2Copier.from(login).map("password", "userId").to(new HashMap<String, Object>()).get("userId"));
    }

    public interface UserSummary {
        String getName();

        boolean isActive();
    }

    @Test
    void propertiesOfAnInterfaceProxyAreCopiedToAMap() {
        // Spring Data 의 인터페이스 프로젝션은 JDK 프록시라 필드가 없다
        UserSummary summary = (UserSummary) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { UserSummary.class },
                (proxy, method, args) -> method.getName().equals("getName") ? "neo" : true);
        assertEquals(Map.of("name", "neo", "active", true), S2Copier.from(summary).to(new HashMap<String, Object>()));
    }

    public static class Card {
        private String number = "1234-5678";
        private Card backup;

        public String getNumber() {
            return "****-" + number.substring(number.length() - 4);
        }

        public void setNumber(String number) {
            this.number = number.replace("-", "");
        }
    }

    public static class CardDto {
        public String number;
    }

    @Test
    void aCloneKeepsTheStoredValues() {
        Card card = new Card();
        card.backup = new Card();
        // 같은 클래스의 새 객체는 getter 가 가린 값이 아니라 저장된 값을 받는다
        Card copy = S2Copier.from(card).deep().to(Card.class);
        assertEquals("1234-5678", copy.number);
        assertEquals("1234-5678", copy.backup.number);
        // 다른 타입이나 이미 있는 객체에는 getter·setter 를 거쳐 복사한다
        assertEquals("****-5678", S2Copier.from(card).to(CardDto.class).number);
        assertEquals("****5678", S2Copier.from(card).to(new Card()).number);
    }

    public static class Page extends ArrayList<Object> {
        private static final long serialVersionUID = 1L;
        private int total;

        public int getTotal() {
            return total;
        }
    }

    public static class FixedPage extends ArrayList<Object> {
        private static final long serialVersionUID = 1L;
        public int total;

        public FixedPage(int total) {
            this.total = total;
        }
    }

    public static class ByLength extends TreeMap<String, Object> {
        private static final long serialVersionUID = 1L;
        public String label;

        public ByLength() {
            super(java.util.Comparator.comparingInt(String::length));
        }
    }

    public static class Result {
        public List<Object> page;
        public Map<String, Object> map;
    }

    @Test
    void propertiesAddedToACollectionAreCopied() {
        Page page = new Page();
        page.add(new Child());
        page.total = 42;
        assertEquals(42, S2Util.getValue(page, "total", Integer.class));
        assertSame(page.get(0), S2Util.getValue(page, "0"));
        assertNull(S2Util.getValue(new ArrayList<>(List.of(1)), "modCount"));

        Page copy = S2Copier.from(page).to(Page.class);
        assertEquals(42, copy.total);
        assertEquals(page, copy);
        assertEquals(Map.of("total", 42), S2Copier.from(page).to(new HashMap<String, Object>()));

        Result result = new Result();
        result.page = page;
        ByLength map = new ByLength();
        map.label = "길이";
        map.put("a", 1);
        result.map = map;
        Result deep = S2Copier.from(result).deep().to(Result.class);
        assertEquals(42, assertInstanceOf(Page.class, deep.page).total);
        assertNotSame(page.get(0), deep.page.get(0));
        assertEquals(1, deep.page.size());
        // 클래스 객체가 든 목록
        result.page = new ArrayList<>(List.of(String.class, int[].class, Child.class));
        assertEquals(result.page, S2Copier.from(result).deep().to(Result.class).page);
        // 비교자를 생성자에서 새로 만들면 같은 정렬인지 알 수 없어 원본을 함께 쓴다
        assertSame(map, deep.map);
        result.page = new FixedPage(3);
        assertSame(result.page, S2Copier.from(result).deep().to(Result.class).page);
    }

    @Test
    void aCollectionThatCannotBeReadIsReported() {
        Result result = new Result();
        // 세션이 닫힌 뒤의 지연 로딩 목록
        result.page = new java.util.AbstractList<>() {
            @Override
            public Object get(int index) {
                throw new IllegalStateException("no session");
            }

            @Override
            public int size() {
                throw new IllegalStateException("no session");
            }
        };
        var e = assertThrows(S2PropertyAccessException.class, () -> S2Copier.from(result).deep().to(Result.class));
        assertEquals("no session", e.getCause().getMessage());
    }
}
