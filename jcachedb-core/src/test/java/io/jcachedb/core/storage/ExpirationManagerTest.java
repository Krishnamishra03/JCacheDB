package io.jcachedb.core.storage;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class ExpirationManagerTest {

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;
        private final ZoneId zone;

        MutableClock(long initialMillis) {
            this(initialMillis, ZoneOffset.UTC);
        }

        private MutableClock(long initialMillis, ZoneId zone) {
            this.millis = new AtomicLong(initialMillis);
            this.zone = zone;
        }

        void advanceMillis(long delta) {
            millis.addAndGet(delta);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(millis.get(), zone);
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }

        @Override
        public long millis() {
            return millis.get();
        }
    }

    @Test
    void shouldLazilyExpireKeysAndNeverReturnExpiredValues() {
        MutableClock clock = new MutableClock(1_000_000L);
        InMemoryStorageEngine engine = new InMemoryStorageEngine(clock);

        assertThat(engine.setWithOptions("otp", "458921".getBytes(StandardCharsets.UTF_8), 60_000L, false, false, false)).isTrue();
        assertThat(engine.ttlMillis("otp")).isEqualTo(60_000L);
        assertThat(engine.getString("otp")).contains("458921");

        clock.advanceMillis(59_999L);
        assertThat(engine.ttlMillis("otp")).isEqualTo(1L);
        assertThat(engine.exists("otp")).isTrue();

        clock.advanceMillis(1L);
        assertThat(engine.getString("otp")).isEmpty();
        assertThat(engine.ttlMillis("otp")).isEqualTo(-2L);
        assertThat(engine.getExpiredKeysCount()).isEqualTo(1L);
    }

    @Test
    void shouldActivelyPurgeExpiredKeysAndDiscardStaleVersionEvents() {
        MutableClock clock = new MutableClock(1_000_000L);
        InMemoryStorageEngine engine = new InMemoryStorageEngine(clock);

        // Schedule short TTL, then overwrite with longer TTL (creates stale event in min-heap)
        engine.setWithOptions("session", "v1".getBytes(StandardCharsets.UTF_8), 100L, false, false, false);
        engine.setWithOptions("session", "v2".getBytes(StandardCharsets.UTF_8), 500L, false, false, false);
        // Key that will be persisted before expiry
        engine.setWithOptions("keep", "alive".getBytes(StandardCharsets.UTF_8), 100L, false, false, false);
        assertThat(engine.persist("keep")).isTrue();
        assertThat(engine.ttlMillis("keep")).isEqualTo(-1L);

        // Advance past the stale 100ms expiry
        clock.advanceMillis(150L);
        int removed = engine.purgeExpired(100);
        assertThat(removed).isZero();
        assertThat(engine.getExpirationManager().getStaleDiscardedCount()).isEqualTo(2L);
        assertThat(engine.getString("session")).contains("v2");
        assertThat(engine.getString("keep")).contains("alive");

        // Advance past the 500ms expiry
        clock.advanceMillis(400L);
        assertThat(engine.purgeExpired(100)).isEqualTo(1);
        assertThat(engine.exists("session")).isFalse();
        assertThat(engine.exists("keep")).isTrue();
    }

    @Test
    void shouldSupportSetOptionsNxXxKeepTtlAndGetDel() {
        MutableClock clock = new MutableClock(5_000_000L);
        InMemoryStorageEngine engine = new InMemoryStorageEngine(clock);

        // XX on missing key fails
        assertThat(engine.setWithOptions("k", "v1".getBytes(StandardCharsets.UTF_8), null, false, true, false)).isFalse();
        // NX on missing key succeeds with TTL
        assertThat(engine.setWithOptions("k", "v1".getBytes(StandardCharsets.UTF_8), 10_000L, true, false, false)).isTrue();
        // NX on existing key fails
        assertThat(engine.setWithOptions("k", "v2".getBytes(StandardCharsets.UTF_8), null, true, false, false)).isFalse();
        // XX + KEEPTTL updates value while keeping remaining TTL
        clock.advanceMillis(3_000L);
        assertThat(engine.setWithOptions("k", "v2".getBytes(StandardCharsets.UTF_8), null, false, true, true)).isTrue();
        assertThat(engine.getString("k")).contains("v2");
        assertThat(engine.ttlMillis("k")).isEqualTo(7_000L);

        // GETDEL returns and removes live key
        assertThat(engine.getAndDelete("k")).map(b -> new String(b, StandardCharsets.UTF_8)).contains("v2");
        assertThat(engine.getAndDelete("k")).isEmpty();

        // EXPIRE <= 0 deletes immediately
        engine.set("temp", "bye");
        assertThat(engine.expire("temp", 0L)).isTrue();
        assertThat(engine.exists("temp")).isFalse();
    }
}
