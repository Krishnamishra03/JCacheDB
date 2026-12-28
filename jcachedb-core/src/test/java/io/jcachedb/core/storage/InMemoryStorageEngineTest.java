package io.jcachedb.core.storage;

import io.jcachedb.core.exception.InvalidArgumentException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryStorageEngineTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-28T06:00:00Z");
    private InMemoryStorageEngine engine;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
        engine = new InMemoryStorageEngine(fixedClock);
    }

    @Test
    void shouldPassPhaseOneVerificationSequence() {
        engine.set("name", "Krishna");
        assertThat(engine.getString("name")).contains("Krishna");

        engine.set("city", "Indore");
        assertThat(engine.getString("city")).contains("Indore");

        assertThat(engine.exists("name")).isTrue();
        assertThat(engine.delete("name")).isTrue();
        assertThat(engine.getString("name")).isEmpty();
        assertThat(engine.size()).isEqualTo(1);
    }

    @Test
    void shouldOverwriteValueAndIncrementVersion() {
        engine.set("lang", "Java 17");
        long v1 = engine.getEntry("lang").orElseThrow().getVersion();

        engine.set("lang", "Java 21");
        CacheEntry updated = engine.getEntry("lang").orElseThrow();

        assertThat(updated.getValueAsString()).isEqualTo("Java 21");
        assertThat(updated.getVersion()).isGreaterThan(v1);
        assertThat(updated.getCreatedAtMillis()).isEqualTo(FIXED_INSTANT.toEpochMilli());
    }

    @Test
    void shouldStoreAndRetrieveBinarySafeValuesWithoutExternalMutation() {
        byte[] binary = new byte[]{0x00, 0x01, 0x7F, (byte) 0x80, (byte) 0xFF};
        engine.set("bin", binary);
        binary[2] = 0x42;

        Optional<byte[]> loaded = engine.get("bin");
        assertThat(loaded).isPresent();
        assertThat(loaded.get()).containsExactly(0x00, 0x01, 0x7F, (byte) 0x80, (byte) 0xFF);

        loaded.get()[0] = 0x55;
        assertThat(engine.get("bin").orElseThrow())
                .containsExactly(0x00, 0x01, 0x7F, (byte) 0x80, (byte) 0xFF);
    }

    @Test
    void shouldHandleMissingKeysDeleteAndClear() {
        assertThat(engine.exists("missing")).isFalse();
        assertThat(engine.get("missing")).isEmpty();
        assertThat(engine.delete("missing")).isFalse();
        assertThat(engine.size()).isZero();

        engine.set("a", "1");
        engine.set("b", "2");
        assertThat(engine.size()).isEqualTo(2);

        engine.clear();
        assertThat(engine.size()).isZero();
        assertThat(engine.exists("a")).isFalse();
    }

    @Test
    void shouldValidateKeysValuesAndClock() {
        assertThatThrownBy(() -> new InMemoryStorageEngine(null))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.set(null, "v"))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.set("", "v"))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.set("k", (String) null))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.set("k", (byte[]) null))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.get(null))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.delete(""))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.exists(null))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> engine.getEntry(""))
                .isInstanceOf(InvalidArgumentException.class);
    }

    @Test
    void shouldSupportConcurrentWritesAndReadsSafely() throws Exception {
        int threads = 16;
        int keysPerThread = 250;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int t = 0; t < threads; t++) {
                final int threadId = t;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                    for (int i = 0; i < keysPerThread; i++) {
                        String key = "t" + threadId + ":k" + i;
                        String val = "v" + i;
                        engine.set(key, val);
                        assertThat(engine.getString(key)).contains(val);
                    }
                }));
            }

            ready.await();
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(engine.size()).isEqualTo(threads * keysPerThread);
        assertThat(engine.getCurrentVersion()).isEqualTo((long) threads * keysPerThread);
    }
}
