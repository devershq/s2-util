package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.IntStream;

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

    /** 생성 함수가 대기 한도보다 느려도 기다리던 스레드가 한꺼번에 읽지 않는다(처음 1번 + 이어받은 1번). */
    @Test
    void slow_loader_does_not_send_every_waiting_thread_to_the_source() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        List<Optional<String>> values = together(() -> resolve("test-once-slow-many", "k", k -> {
            loads.incrementAndGet();
            sleep(3000);
            return Optional.of("v");
        }));
        assertTrue(values.stream().allMatch(Optional.of("v")::equals), values + " loads=" + loads.get());
        assertTrue(loads.get() <= 2, "loads=" + loads.get());
    }

    /** 늦게 와서 아직 처음 기다리는 중인 스레드도 이어받은 쪽이 끝나면 그 결과를 쓴다(저마다 다시 읽지 않는다). */
    @Test
    void threads_that_came_later_share_the_result_of_the_successor() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch never = new CountDownLatch(1);
        Function<String, Optional<String>> loader = k -> {
            if (loads.incrementAndGet() == 1) {
                loading.countDown();
                await(never);
            } else {
                sleep(300);
            }
            return Optional.of("v");
        };
        pool.submit(() -> resolve("test-once-late", "k", loader));
        await(loading);
        Future<Optional<String>> successor = pool.submit(() -> resolve("test-once-late", "k", loader));
        sleep(500);
        List<Optional<String>> values = together(() -> resolve("test-once-late", "k", loader));
        int loaded = loads.get();
        never.countDown();
        assertEquals(Optional.of("v"), successor.get());
        assertTrue(values.stream().allMatch(Optional.of("v")::equals), values.toString());
        assertEquals(2, loaded);
    }

    /** 병렬 스트림의 스레드가 모두 기다려도, 생성 함수가 같은 풀에 맡긴 작업은 바로 돈다(제한 시간까지 멈추지 않음). */
    @Test
    void waiting_pool_threads_do_not_starve_the_loader() {
        for (int round = 0; round < 5; round++) {
            String name = "test-once-starve-" + round;
            long start = System.nanoTime();
            IntStream.range(0, 100).parallel().forEach(i -> resolve(name, "k", k -> Optional.of(CompletableFuture.supplyAsync(() -> {
                sleep(20);
                return "v";
            }).join())));
            long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertTrue(millis < 1000, "round " + round + ": " + millis + "ms");
        }
    }

    /** 기다리는 사이 그 키가 버려져도 한꺼번에 읽지 않고 한 스레드만 새로 읽는다. */
    @Test
    void waiting_threads_share_one_load_after_the_key_was_invalidated() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch never = new CountDownLatch(1);
        Function<String, Optional<String>> loader = k -> {
            if (loads.incrementAndGet() == 1) {
                loading.countDown();
                await(never);
            } else {
                sleep(300);
            }
            return Optional.of("v");
        };
        pool.submit(() -> resolve("test-once-dropped", "k", loader));
        await(loading);
        pool.submit(() -> {
            sleep(500);
            S2Cache.invalidate("test-once-dropped", "k");
        });
        List<Optional<String>> values = together(() -> resolve("test-once-dropped", "k", loader));
        int loaded = loads.get();
        never.countDown();
        assertTrue(values.stream().allMatch(Optional.of("v")::equals), values.toString());
        assertEquals(2, loaded);
    }

    /** 먼저 읽던 쪽이 느리게 실패해도 이어받은 쪽의 결과를 같이 쓴다. */
    @Test
    void slow_failure_does_not_wake_the_threads_waiting_for_the_successor() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        CountDownLatch loading = new CountDownLatch(1);
        Future<Optional<String>> first = pool.submit(() -> resolve("test-once-slow-fail", "k", k -> {
            loading.countDown();
            sleep(2500);
            throw new IllegalStateException("timeout");
        }));
        await(loading);
        List<Optional<String>> values = together(() -> resolve("test-once-slow-fail", "k", k -> {
            loads.incrementAndGet();
            sleep(1200);
            return Optional.of("v");
        }));
        assertTrue(values.stream().allMatch(Optional.of("v")::equals));
        assertEquals("timeout", failure(first).getMessage());
        assertEquals(1, loads.get());
    }

    /** A → B → A 처럼 서로를 부르는 생성 함수는 스택이 넘치는 대신 원인을 알리는 예외로 끝나고, 캐시는 계속 쓸 수 있다. */
    @Test
    void circular_loaders_fail_with_a_clear_message() {
        for (int i = 0; i < 2; i++) {
            var e = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> circular("test-once-cycle", "a"));
            assertTrue(e.getMessage().contains("Circular loader") && e.getMessage().contains("test-once-cycle"), e.getMessage());
        }
        assertEquals(Optional.of("ok"), resolve("test-once-cycle", "a", k -> Optional.of("ok")));
    }

    private static Optional<String> circular(String cache, String key) {
        return resolve(cache, key, k -> circular(cache, k.equals("a") ? "b" : "a"));
    }

    /** 두 스레드가 서로의 키에서 시작해도 끝없이 이어받지 않고 같은 예외로 끝난다. */
    @Test
    void circular_loaders_entered_from_both_ends_fail_too() throws Exception {
        CountDownLatch both = new CountDownLatch(2);
        Future<Optional<String>> a = pool.submit(() -> crossing("a", both));
        Future<Optional<String>> b = pool.submit(() -> crossing("b", both));
        assertTrue(failure(a).getMessage().contains("Circular loader"));
        assertTrue(failure(b).getMessage().contains("Circular loader"));
    }

    private static Optional<String> crossing(String key, CountDownLatch both) {
        return resolve("test-once-crossing", key, k -> {
            both.countDown();
            await(both);
            return crossing(k.equals("a") ? "b" : "a", both);
        });
    }

    /** 공용 풀의 스레드는 기다리는 동안 다른 작업을 대신 실행해 같은 키를 찾는 작업이 한 스택에 겹친다 — 순환으로 보지 않는다. */
    @Test
    void work_stealing_is_not_mistaken_for_a_circular_loader() {
        for (int round = 0; round < 10; round++) {
            String key = "k" + round;
            Function<String, Optional<String>> loader = k -> Optional.of(CompletableFuture.supplyAsync(() -> {
                sleep(5);
                return "v";
            }).join());
            List<Optional<String>> values = CompletableFuture.supplyAsync(() -> IntStream.range(0, 100)
                    .mapToObj(i -> CompletableFuture.supplyAsync(() -> resolve("test-once-steal", key, loader)))
                    .toList().stream().map(CompletableFuture::join).toList()).join();
            assertTrue(values.stream().allMatch(Optional.of("v")::equals));
        }
    }

    @Test
    void value_type_may_be_primitive() {
        for (int i = 0; i < 2; i++) {
            assertEquals(Optional.of(7), S2Cache.resolve("test-primitive-value", "k", String.class, int.class, 10, 0, k -> Optional.of(7)));
        }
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

    @Test
    void value_of_a_slow_load_that_was_taken_over_is_not_kept_after_an_invalidation() throws Exception {
        for (boolean whileTakenOver : new boolean[] { true, false }) {
            String name = "test-once-takeover-" + whileTakenOver;
            CountDownLatch slowLoading = new CountDownLatch(1);
            CountDownLatch slowGo = new CountDownLatch(1);
            Future<Optional<String>> slow = pool.submit(() -> resolve(name, "k", k -> {
                slowLoading.countDown();
                await(slowGo);
                return Optional.of("old");
            }));
            await(slowLoading);
            // 기다리다 지쳐 이어받은 스레드 — 버리는 시점이 이어받아 읽는 중일 때와 다 읽은 뒤일 때를 모두 본다
            CountDownLatch nextLoading = new CountDownLatch(1);
            CountDownLatch nextGo = new CountDownLatch(whileTakenOver ? 1 : 0);
            Future<Optional<String>> next = pool.submit(() -> resolve(name, "k", k -> {
                nextLoading.countDown();
                await(nextGo);
                return Optional.of("old");
            }));
            await(nextLoading);
            if (!whileTakenOver) {
                next.get();
            }
            S2Cache.invalidate(name, "k");
            nextGo.countDown();
            next.get();
            slowGo.countDown();
            slow.get();
            assertEquals(Optional.of("new"), resolve(name, "k", k -> Optional.of("new")), name);
        }
    }

    @Test
    void slow_load_that_was_taken_over_is_still_cached() throws Exception {
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch go = new CountDownLatch(1);
        Future<Optional<String>> slow = pool.submit(() -> resolve("test-once-slow", "k", k -> {
            loading.countDown();
            await(go);
            return Optional.of("slow");
        }));
        await(loading);
        CountDownLatch nextLoading = new CountDownLatch(1);
        CountDownLatch nextGo = new CountDownLatch(1);
        Future<Optional<String>> next = pool.submit(() -> resolve("test-once-slow", "k", k -> {
            nextLoading.countDown();
            await(nextGo);
            return Optional.of("next");
        }));
        await(nextLoading);
        go.countDown();
        slow.get();
        // 버린 적이 없으면 늦게 끝난 값도 쓴다 — 늘 오래 걸리는 로더의 값이 이어받기 때문에 영영 캐시되지 않는 일이 없게
        assertEquals(Optional.of("slow"), resolve("test-once-slow", "k", k -> Optional.of("not loaded")));
        nextGo.countDown();
        next.get();
    }

    @Test
    void key_that_is_read_all_the_time_still_expires() {
        AtomicInteger source = new AtomicInteger(1);
        Function<String, Optional<Integer>> loader = k -> Optional.of(source.get());
        assertEquals(Optional.of(1), S2Cache.resolve("test-expiry-hot", "k", String.class, Integer.class, 10, 300, loader));
        source.set(2);
        // Caffeine 백엔드는 만료에 0~2초를 더한다. 읽을 때마다 만료가 미뤄지면 끝까지 옛 값이 나온다
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(6);
        Optional<Integer> value = Optional.empty();
        while (!value.equals(Optional.of(2)) && System.nanoTime() < deadline) {
            sleep(20);
            value = S2Cache.resolve("test-expiry-hot", "k", String.class, Integer.class, 10, 300, loader);
        }
        assertEquals(Optional.of(2), value);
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
