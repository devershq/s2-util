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
        for (int i = 0; i < 150; i++) {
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
            for (int i = 0; i < 3; i++) {
                S2Copier.from(new Post()).exclude("archive").to(PostView.class);
            }
        } finally {
            S2LogManager.setLoggerFactory(original);
        }
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("publish") && warnings.get(0).contains("map("), warnings.toString());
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
}
