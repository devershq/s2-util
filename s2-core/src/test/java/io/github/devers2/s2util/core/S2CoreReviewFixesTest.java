package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.*;

import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.core.cache.S2OptimisticCache;

/** 2.3.0 전체 리뷰에서 찾은 S2Util·S2Cache 결함의 회귀 시험. */
class S2CoreReviewFixesTest {

    public enum Op {
        PLUS {
            @Override
            int sign() {
                return 1;
            }
        },
        MINUS {
            @Override
            int sign() {
                return -1;
            }
        };

        abstract int sign();
    }

    public static class Vo {
        private String name;
        private List<String> items = new ArrayList<>(List.of("a"));
        private final Set<String> tags = new HashSet<>(Set.of("t"));
        private final Map<String, Integer> map = new HashMap<>(Map.of("k", 1));
        private final Op op = Op.MINUS;
        private final char grade = 'A';
        private final Class<?> type = Vo.class;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public List<String> getItems() {
            return items;
        }

        public Set<String> getTags() {
            return tags;
        }

        public Map<String, Integer> getMap() {
            return map;
        }

        public Op getOp() {
            return op;
        }

        public char getGrade() {
            return grade;
        }

        public Class<?> getType() {
            return type;
        }
    }

    public record Person(String first, String last) {
        public String getFullName() {
            return first + " " + last;
        }
    }

    @Test
    void propertyPathsCannotReachTheClassLoader() {
        Vo vo = new Vo();
        for (String path : List.of("class", "getClass", "class.classLoader", "class.module.classLoader", "class.protectionDomain",
                "type.classLoader", "type.module", "type.protectionDomain")) {
            assertNull(S2Util.<Vo, String, Object>getValue(vo, path), path);
        }
        assertFalse(S2Util.setValue(vo, "class.classLoader.defaultAssertionStatus", true));
        assertFalse(S2Util.setValue(vo, "type.classLoader.defaultAssertionStatus", true));
        assertFalse(S2Util.setValueAll(vo, Map.of("name", "kim", "class.module.classLoader.defaultAssertionStatus", true)));
        assertEquals("kim", vo.getName());
        // 이름이 class 인 Map 키는 그대로 읽는다
        assertEquals("A", S2Util.<Object, String, Object>getValue(Map.of("class", "A"), "class"));
    }

    @Test
    void collectionAndEnumDefaultsAcceptValuesOfTheSameKind() {
        Vo vo = new Vo();
        assertEquals(List.of("a"), S2Util.<Vo, String, List<String>>getValue(vo, "items", List.of()));
        vo.items = List.of("b");
        assertEquals(List.of("b"), S2Util.<Vo, String, List<String>>getValue(vo, "items", new ArrayList<>()));
        assertEquals(Set.of("t"), S2Util.<Vo, String, Set<String>>getValue(vo, "tags", Set.of()));
        assertEquals(Map.of("k", 1), S2Util.<Vo, String, Map<String, Integer>>getValue(vo, "map", Map.of()));
        assertEquals(Op.MINUS, S2Util.<Vo, String, Op>getValue(vo, "op", Op.PLUS));
        assertEquals(Op.MINUS, S2Util.cast("MINUS", Op.PLUS));
        // 종류가 다르면 문서대로 기본값
        assertEquals(List.of("z"), S2Util.<Vo, String, List<String>>getValue(vo, "tags", List.of("z")));
        assertThrows(ClassCastException.class, () -> S2Util.cast("x", List.class));
    }

    @Test
    void characterConversion() {
        assertEquals('A', S2Util.<Vo, String, Character>getValue(new Vo(), "grade", char.class));
        assertEquals('B', S2Util.cast("B", Character.class));
        assertNull(S2Util.cast("BC", Character.class));
    }

    @Test
    void nonStringMapKeysAreFoundInSortedMapsToo() {
        assertEquals("one", S2Util.<Object, Object, Object>getValue(new TreeMap<>(Map.of(1, "one")), "1"));
        assertEquals("one", S2Util.<Object, Object, Object>getValue(new HashMap<>(Map.of("1", "one")), 1));
        assertEquals("n", S2Util.<Object, Object, Object>getValue(new TreeMap<>(Map.of(1, Map.of("name", "n"))), "1.name"));
        assertEquals("v", S2Util.<Object, Object, Object>getValue(new TreeMap<>(Map.of("a.b", "v")), "a.b"));
    }

    @Test
    void recordExtraGettersAndJdkInternalImplementationsAreReadable() {
        assertEquals("a b", S2Util.<Object, Object, Object>getValue(new Person("a", "b"), "fullName"));
        assertEquals("k", S2Util.<Object, Object, Object>getValue(Map.entry("k", "v"), "key"));
        Object node = new HashMap<>(Map.of("k", "v")).entrySet().iterator().next();
        assertEquals("v", S2Util.<Object, Object, Object>getValue(node, "value"));
        assertEquals("b.txt", String.valueOf(S2Util.<Object, Object, Object>getValue(Path.of("a", "b.txt"), "fileName")));
    }

    @Test
    void indexesMustBeExactIntegers() {
        List<String> list = new ArrayList<>(List.of("a"));
        assertNull(S2Util.<Object, Object, Object>getValue(list, 4294967296L));
        assertNull(S2Util.<Object, Object, Object>getValue(list, 0.9));
        assertEquals("a", S2Util.<Object, Object, Object>getValue(list, 0L));
        assertEquals("a", S2Util.<Object, Object, Object>getValue(Map.of("r", new String[][] { { "a" } }), "r[0][0]"));
        assertTrue(S2Util.setValue(list, 0, "b"));
        assertEquals(List.of("b"), list);
        assertFalse(S2Util.setValue(list, 5, "b"));
        assertFalse(S2Util.setValue(List.of("a"), 0, "b"));
    }

    @Test
    void cacheNamesBeyondTheCapAreNotRegistered() throws Exception {
        var field = S2Cache.class.getDeclaredField("DYNAMIC_CACHES");
        field.setAccessible(true);
        Map<?, ?> registry = (Map<?, ?>) field.get(null);
        int cap = Integer.getInteger("s2.cache.dynamic.max_caches", 500);
        try {
            for (int i = 0; i < cap + 50; i++) {
                assertEquals("v", S2Cache.resolve("review-cap-" + i, "k", String.class, String.class, 10, k -> Optional.of("v")).get());
            }
            assertTrue(registry.size() <= cap, "size=" + registry.size());
        } finally {
            for (int i = 0; i < cap + 50; i++) {
                S2Cache.invalidate("review-cap-" + i);
            }
        }
    }

    @Test
    void nullFromTheLoaderIsCachedAsEmpty() {
        int[] calls = { 0 };
        for (int i = 0; i < 3; i++) {
            assertTrue(S2Cache.resolve("review-null", "k", String.class, String.class, 10, k -> {
                calls[0]++;
                return null;
            }).isEmpty());
        }
        assertEquals(1, calls[0]);
    }

    @Test
    void negativeCacheSizeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new S2OptimisticCache<String, String>(-2));
    }

    @Test
    void bundlesAreFoundFromThreadsWhoseContextLoaderCannotSeeTheApp() {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        String bundle = "review_fixes_messages";
        try {
            thread.setContextClassLoader(ClassLoader.getPlatformClassLoader());
            assertTrue(S2Cache.getResourceBundle(bundle, Locale.KOREAN).isPresent());
            assertTrue(S2Cache.getResourceBundle("no_such_bundle", Locale.KOREAN).isEmpty());
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    public static class review_fixes_class_ko extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] { { "a", "class-ko" } };
        }
    }

    /** 있는 로케일로 좁혀 찾아도 JDK 가 고르는 번들과 같아야 한다. */
    @Test
    void narrowedLocalesChooseTheSameBundleAsTheJdk() {
        Locale original = Locale.getDefault();
        String classBundle = S2CoreReviewFixesTest.class.getName() + "$review_fixes_class";
        try {
            for (Locale defaultLocale : List.of(Locale.KOREA, Locale.ENGLISH, Locale.FRANCE)) {
                Locale.setDefault(defaultLocale);
                for (String tag : List.of("ko-KR", "ko", "en-US", "en", "fr-CA", "ja", "zh-Hant-TW", "zh-TW", "zh-HK", "zh-CN", "zh", "zh-Hant",
                        "nb-NO", "nn", "no-NO-x-lvariant-NY", "he-IL", "id", "sr-Latn-RS", "sr-RS", "de-DE-x-lvariant-A-B", "de-Abcd-DE",
                        "und", "und-KR", "ko-KR-x-abc", "ko-Abcd-KR", "ko-ZZ")) {
                    Locale locale = Locale.forLanguageTag(tag);
                    assertEquals(ResourceBundle.getBundle("review_fixes_messages", locale).getString("a"),
                            S2Cache.getResourceBundle("review_fixes_messages", locale).orElseThrow().getString("a"),
                            tag + " / 기본 " + defaultLocale);
                }
                assertEquals("class-ko", S2Cache.getResourceBundle(classBundle, Locale.KOREA).orElseThrow().getString("a"));
            }
        } finally {
            Locale.setDefault(original);
        }
    }

    /** 요청에서 온 처음 보는 로케일을 JDK 에 그대로 넘기면 찾아본 이름이 로더에 영구히 쌓인다. */
    @Test
    void unknownLocalesAreNotPassedToTheClassLoader() {
        var tried = new HashSet<String>();
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("review_fixes_messages")) {
                    tried.add(name);
                }
                return super.loadClass(name, resolve);
            }
        };
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        thread.setContextClassLoader(loader);
        try {
            for (char c = 'a'; c <= 'z'; c++) {
                assertTrue(S2Cache.getResourceBundle("review_fixes_messages", Locale.forLanguageTag("q" + c + c + "-KR")).isPresent());
            }
        } finally {
            thread.setContextClassLoader(original);
        }
        assertTrue(tried.stream().noneMatch(name -> name.contains("_q")), tried.toString());
    }

    @Test
    void constructorFailureMessageDoesNotContainArgumentValues() {
        var e = assertThrows(RuntimeException.class, () -> S2Util.createInstance(Failing.class, "secret-1234"));
        assertFalse(e.getMessage().contains("secret-1234"), e.getMessage());
    }

    public static class Failing {
        public Failing(String password) {
            throw new IllegalStateException("x");
        }
    }
}
