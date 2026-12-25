package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.*;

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
}
