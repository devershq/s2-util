package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** {@link S2Cache#resolve} — 같은 키를 동시에 찾으면 한 번만 읽고 결과를 같이 쓴다. */
@Timeout(30)
class S2CacheConcurrentLoadTest {

    private static final int THREADS = 32;

    private final ExecutorService pool = Executors.newCachedThreadPool();

    @AfterEach
    void stop() {
        pool.shutdownNow();
    }

    @Test
    void concurrent_misses_of_one_key_load_once() throws Exception {
        // 앞 스레드가 막 넣은 직후에 도착하는 경우까지 걸리게 여러 번 겹쳐 본다
        for (int round = 0; round < 300; round++) {
            String key = "k" + round;
            AtomicInteger loads = new AtomicInteger();
            List<Optional<String>> values = together(() -> resolve("test-once", key, k -> {
                loads.incrementAndGet();
                Thread.yield();
                return Optional.of("v-" + k);
            }));
            assertEquals(1, loads.get(), key);
            assertTrue(values.stream().allMatch(Optional.of("v-" + key)::equals), key);
        }
    }

    @Test
    void empty_result_is_shared_too() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        List<Optional<String>> values = together(() -> resolve("test-once-empty", "k", k -> {
            loads.incrementAndGet();
            sleep(100);
            return Optional.empty();
        }));
        assertEquals(1, loads.get());
        assertTrue(values.stream().allMatch(Optional::isEmpty));
    }

    @Test
    void different_keys_do_not_wait_for_each_other() throws Exception {
        CountDownLatch bothLoading = new CountDownLatch(2);
        Function<String, Optional<String>> loader = k -> {
            bothLoading.countDown();
            return Optional.of(await(bothLoading) ? k : "blocked");
        };
        Future<Optional<String>> a = pool.submit(() -> resolve("test-once-keys", "a", loader));
        Future<Optional<String>> b = pool.submit(() -> resolve("test-once-keys", "b", loader));
        assertEquals(Optional.of("a"), a.get());
        assertEquals(Optional.of("b"), b.get());
    }

    @Test
    void failure_of_the_loading_thread_is_not_handed_to_the_waiting_ones() throws Exception {
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch fail = new CountDownLatch(1);
        Future<Optional<String>> first = pool.submit(() -> resolve("test-once-fail", "k", k -> {
            loading.countDown();
            await(fail);
            throw new IllegalStateException("boom");
        }));
        await(loading);
        Future<Optional<String>> second = pool.submit(() -> resolve("test-once-fail", "k", k -> Optional.of("ok")));
        sleep(100);
        assertTrue(!second.isDone());
        fail.countDown();
        assertEquals(Optional.of("ok"), second.get());
        assertEquals("boom", failure(first).getMessage());
        // 실패는 남지 않는다
        assertEquals(Optional.of("again"), resolve("test-once-fail", "k", k -> Optional.of("again")));
    }

    @Test
    void loader_that_asks_for_its_own_key_does_not_wait_for_itself() {
        long start = System.nanoTime();
        Optional<String> value = resolve("test-once-nested", "k",
                k -> Optional.of("outer-" + resolve("test-once-nested", k, x -> Optional.of("inner")).orElseThrow()));
        assertEquals(Optional.of("outer-inner"), value);
        assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(1));
    }

    @Test
    void waiting_is_bounded_when_the_loading_thread_hangs() throws Exception {
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch never = new CountDownLatch(1);
        pool.submit(() -> resolve("test-once-hang", "k", k -> {
            loading.countDown();
            await(never);
            return Optional.of("late");
        }));
        await(loading);
        // 기다리던 스레드가 이어받아 읽고, 그 값이 캐시에 남아 뒤에 오는 조회는 기다리지 않는다
        assertEquals(Optional.of("own"), resolve("test-once-hang", "k", k -> Optional.of("own")));
        long start = System.nanoTime();
        assertEquals(Optional.of("own"), resolve("test-once-hang", "k", k -> Optional.of("not loaded")));
        assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(1));
        never.countDown();
    }

    @Test
    void value_read_before_an_invalidation_is_not_kept() throws Exception {
        for (boolean byKey : new boolean[] { true, false }) {
            String name = "test-once-invalidate-" + byKey;
            CountDownLatch loading = new CountDownLatch(1);
            CountDownLatch go = new CountDownLatch(1);
            Future<Optional<String>> old = pool.submit(() -> resolve(name, "k", k -> {
                loading.countDown();
                await(go);
                return Optional.of("old");
            }));
            await(loading);
            if (byKey) {
                S2Cache.invalidate(name, "k");
            } else {
                S2Cache.invalidate(name);
            }
            // 버린 뒤의 조회는 앞서 읽던 결과를 기다리지 않는다
            assertEquals(Optional.of("new"), resolve(name, "k", k -> Optional.of("new")));
            go.countDown();
            old.get();
            assertTrue(!Optional.of("old").equals(resolve(name, "k", k -> Optional.of("new"))));
        }
    }

    private static Optional<String> resolve(String name, String key, Function<String, Optional<String>> loader) {
        return S2Cache.resolve(name, key, String.class, String.class, 1000, 60_000, loader);
    }

    private <T> List<T> together(Callable<T> task) throws Exception {
        CountDownLatch ready = new CountDownLatch(THREADS);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                await(ready);
                return task.call();
            }));
        }
        List<T> values = new ArrayList<>();
        for (Future<T> future : futures) {
            values.add(future.get());
        }
        return values;
    }

    private static Throwable failure(Future<?> future) throws InterruptedException {
        try {
            future.get();
        } catch (java.util.concurrent.ExecutionException e) {
            return e.getCause();
        }
        throw new AssertionError("expected a failure");
    }

    private static boolean await(CountDownLatch latch) {
        try {
            return latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
