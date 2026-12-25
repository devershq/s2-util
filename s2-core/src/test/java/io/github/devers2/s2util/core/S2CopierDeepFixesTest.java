package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ConcurrentSkipListSet;

import org.junit.jupiter.api.Test;

/** S2Copier.deep() 이 만들 수 없는 컬렉션·중첩 레코드를 잃거나 공유하던 문제의 회귀 시험 */
class S2CopierDeepFixesTest {

    public static class NoDefault extends ArrayList<String> {
        private static final long serialVersionUID = 1L;

        public NoDefault(int size) {
            super(size);
        }
    }

    public static class Special {
        public ConcurrentSkipListSet<String> set;
        public ConcurrentSkipListMap<String, List<String>> map;
        public ConcurrentNavigableMap<String, String> navigable;
        public BlockingQueue<String> queue;
        public ArrayBlockingQueue<String> bounded;
        public NoDefault custom;
        public BlockingQueue<?>[] array;
    }

    public static class Outer {
        public Special inner;
    }

    private static Special special() {
        Special s = new Special();
        s.set = new ConcurrentSkipListSet<>(Comparator.<String>reverseOrder());
        s.set.addAll(List.of("a", "b"));
        s.map = new ConcurrentSkipListMap<>(Comparator.<String>reverseOrder());
        s.map.put("k", new ArrayList<>(List.of("v")));
        s.navigable = new ConcurrentSkipListMap<>(Map.of("n", "1"));
        s.queue = new ArrayBlockingQueue<>(2, false, List.of("q"));
        s.bounded = new ArrayBlockingQueue<>(2, false, List.of("r"));
        s.custom = new NoDefault(1);
        s.custom.add("c");
        s.array = new BlockingQueue<?>[] { s.queue };
        return s;
    }

    private static void check(Special source, Special copy) {
        assertNotSame(source.set, copy.set);
        assertEquals(List.of("b", "a"), new ArrayList<>(copy.set), "the comparator is kept");
        assertNotSame(source.map.get("k"), copy.map.get("k"), "values are deep copied");
        assertEquals(source.map, copy.map);
        assertNotNull(copy.map.comparator());
        assertNotSame(source.navigable, copy.navigable);
        assertEquals(source.navigable, copy.navigable);
        // 같은 종류로 만들 수 없는 것은 잃지 않고 원본을 공유한다
        assertSame(source.queue, copy.queue);
        assertSame(source.bounded, copy.bounded);
        assertSame(source.custom, copy.custom);
        assertSame(source.queue, copy.array[0]);
    }

    @Test
    void collectionsThatCannotBeRecreatedAreSharedNotLost() {
        Special source = special();
        check(source, S2Copier.from(source).deep().to(Special.class));
        Outer outer = new Outer();
        outer.inner = source;
        check(source, S2Copier.from(outer).deep().to(Outer.class).inner);
    }

    public record Tags(String name, List<String> values) {
    }

    public record Plain(int id, String name) {
    }

    public static class HasRecords {
        public Tags tags;
        public List<Tags> all;
        public Plain plain;
        public Loop loop;
    }

    public record Loop(Map<String, Object> holder) {
    }

    @Test
    void nestedRecordsAreDeepCopied() {
        HasRecords source = new HasRecords();
        source.tags = new Tags("t", new ArrayList<>(List.of("a")));
        source.all = new ArrayList<>(List.of(source.tags));
        source.plain = new Plain(1, "p");
        HasRecords copy = S2Copier.from(source).deep().to(HasRecords.class);
        assertEquals(source.tags, copy.tags);
        assertNotSame(source.tags.values(), copy.tags.values());
        assertSame(copy.tags, copy.all.get(0), "the same object is copied once");
        assertSame(source.plain, copy.plain, "nothing to copy inside an immutable record");
        copy.tags.values().add("b");
        assertEquals(List.of("a"), source.tags.values());
    }

    @Test
    void aRecordThatContainsItselfThroughAMapDoesNotRecurseForever() {
        HasRecords source = new HasRecords();
        Map<String, Object> holder = new HashMap<>();
        source.loop = new Loop(holder);
        holder.put("self", source.loop);
        HasRecords copy = S2Copier.from(source).deep().to(HasRecords.class);
        assertNotSame(holder, copy.loop.holder());
        assertTrue(copy.loop.holder().containsKey("self"));
    }

    public static class Failure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        public int code;

        public Failure() {
        }

        public Failure(String message, int code) {
            super(message);
            this.code = code;
        }
    }

    public static class Report {
        public Failure error;
        public List<Exception> all;
    }

    @Test
    void exceptionsAreSharedNotRecreatedWithoutTheirMessage() {
        Report source = new Report();
        source.error = new Failure("재고 없음", 7);
        source.all = new ArrayList<>(List.of(source.error));
        Report copy = S2Copier.from(source).deep().to(Report.class);
        assertSame(source.error, copy.error);
        assertNotSame(source.all, copy.all);
        assertEquals("재고 없음", copy.all.get(0).getMessage());
    }

    public static class Pair extends AbstractMap.SimpleEntry<String, List<String>> {
        private static final long serialVersionUID = 1L;
        public String memo;

        public Pair() {
            super(null, null);
        }

        public Pair(String key, List<String> value) {
            super(key, value);
        }
    }

    public static class Price extends BigDecimal {
        private static final long serialVersionUID = 1L;

        public Price() {
            super(0);
        }

        public Price(String value) {
            super(value);
        }
    }

    public static class SpecialPrice extends Price {
        private static final long serialVersionUID = 1L;
        public String reason;

        public SpecialPrice() {
        }

        public SpecialPrice(String value, String reason) {
            super(value);
            this.reason = reason;
        }
    }

    /** JDK 클래스를 상속했지만 물려받은 값은 없는 클래스 */
    public static class Rate extends Number {
        private static final long serialVersionUID = 1L;
        public double value;

        @Override
        public int intValue() {
            return (int) value;
        }

        @Override
        public long longValue() {
            return (long) value;
        }

        @Override
        public float floatValue() {
            return (float) value;
        }

        @Override
        public double doubleValue() {
            return value;
        }
    }

    public static class Order {
        public Pair pair;
        public Price price;
        public List<Price> prices;
        public Rate rate;
    }

    /** JDK 클래스가 가진 값(SimpleEntry 의 키, BigDecimal 의 수)은 옮길 수 없으므로, 빠진 복사본(null·0) 대신 원본을 공유한다 */
    @Test
    void anObjectThatInheritsValuesFromAJdkClassIsSharedNotRecreatedWithoutThem() {
        Order source = new Order();
        source.pair = new Pair("키", new ArrayList<>(List.of("값")));
        source.pair.memo = "메모";
        source.price = new Price("12.50");
        source.prices = new ArrayList<>(List.of(new SpecialPrice("9.90", "할인")));
        source.rate = new Rate();
        source.rate.value = 0.1;

        Order copy = S2Copier.from(source).deep().to(Order.class);
        assertSame(source.pair, copy.pair);
        assertEquals("키", copy.pair.getKey());
        assertSame(source.price, copy.price);
        assertNotSame(source.prices, copy.prices);
        assertSame(source.prices.get(0), copy.prices.get(0), "a JDK class further up counts too");
        assertNotSame(source.rate, copy.rate, "Number holds no value of its own");
        assertEquals(0.1, copy.rate.value);

        // Map 으로 복사할 때도 같다
        Map<String, Object> map = S2Copier.from(source).deep().to(new HashMap<>());
        assertSame(source.pair, map.get("pair"));
        assertNotSame(source.rate, map.get("rate"));
    }
}
