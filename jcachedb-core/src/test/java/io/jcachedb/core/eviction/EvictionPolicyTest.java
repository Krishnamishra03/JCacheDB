package io.jcachedb.core.eviction;

import io.jcachedb.core.storage.CacheEntry;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class EvictionPolicyTest {

    @Test
    void lruShouldEvictLeastRecentlyUsedKey() {
        LRUEvictionPolicy lru = new LRUEvictionPolicy();
        lru.onInsert("a", CacheEntry.NO_EXPIRATION);
        lru.onInsert("b", CacheEntry.NO_EXPIRATION);
        lru.onInsert("c", CacheEntry.NO_EXPIRATION);

        // Accessing "a" promotes it to most recently used
        lru.onAccess("a");
        assertThat(lru.selectVictim()).contains("b");

        lru.onRemove("b");
        assertThat(lru.selectVictim()).contains("c");

        // Re-inserting "c" promotes it ahead of "a"
        lru.onInsert("c", CacheEntry.NO_EXPIRATION);
        assertThat(lru.selectVictim()).contains("a");

        lru.clear();
        assertThat(lru.selectVictim()).isEmpty();
    }

    @Test
    void lfuShouldEvictLowestFrequencyWithLruTieBreak() {
        LFUEvictionPolicy lfu = new LFUEvictionPolicy();
        lfu.onInsert("a", CacheEntry.NO_EXPIRATION); // freq 1
        lfu.onInsert("b", CacheEntry.NO_EXPIRATION); // freq 1
        lfu.onInsert("c", CacheEntry.NO_EXPIRATION); // freq 1

        lfu.onAccess("a"); // freq 2
        lfu.onAccess("a"); // freq 3
        lfu.onAccess("b"); // freq 2

        assertThat(lfu.selectVictim()).contains("c"); // only freq 1

        lfu.onRemove("c");
        assertThat(lfu.selectVictim()).contains("b"); // freq 2 < freq 3

        lfu.onAccess("b"); // b becomes freq 3 (more recent than a)
        assertThat(lfu.selectVictim()).contains("a"); // tie at freq 3 -> oldest ("a")
    }

    @Test
    void randomPolicyShouldSupportSwapWithLastRemoval() {
        RandomEvictionPolicy random = new RandomEvictionPolicy(new Random(42L));
        random.onInsert("k1", CacheEntry.NO_EXPIRATION);
        random.onInsert("k2", CacheEntry.NO_EXPIRATION);
        random.onInsert("k3", CacheEntry.NO_EXPIRATION);

        random.onRemove("k1");
        assertThat(random.selectVictim()).isPresent();
        assertThat(random.selectVictim().orElseThrow()).isIn("k2", "k3");

        random.onRemove("k2");
        assertThat(random.selectVictim()).contains("k3");

        random.onRemove("k3");
        assertThat(random.selectVictim()).isEmpty();
    }

    @Test
    void volatileTtlShouldEvictEarliestExpiringKeyOnly() {
        VolatileTTLEvictionPolicy policy = new VolatileTTLEvictionPolicy();
        policy.onInsert("persistent", CacheEntry.NO_EXPIRATION);
        policy.onInsert("late", 5_000L);
        policy.onInsert("soon", 1_000L);
        policy.onInsert("mid", 3_000L);

        assertThat(policy.selectVictim()).contains("soon");

        // Updating "soon" to persist removes it from eviction candidates
        policy.onInsert("soon", CacheEntry.NO_EXPIRATION);
        assertThat(policy.selectVictim()).contains("mid");

        policy.onRemove("mid");
        policy.onRemove("late");
        assertThat(policy.selectVictim()).isEmpty();
    }

    @Test
    void noEvictionShouldAlwaysReturnEmpty() {
        NoEvictionPolicy policy = NoEvictionPolicy.INSTANCE;
        policy.onInsert("a", CacheEntry.NO_EXPIRATION);
        assertThat(policy.selectVictim()).isEmpty();
    }

    @Test
    void memoryManagerShouldTrackEstimatesAndDetectOversizedEntries() {
        MemoryManager manager = new MemoryManager(1_024L, 2L, new LRUEvictionPolicy());

        assertThat(manager.isOversized(1_025L)).isTrue();
        assertThat(manager.isOversized(512L)).isFalse();

        manager.adjustEstimatedBytes(600L);
        assertThat(manager.getEstimatedUsedBytes()).isEqualTo(600L);
        assertThat(manager.needsEviction(500L, 2L)).isTrue(); // exceeds maxMemoryBytes
        assertThat(manager.needsEviction(100L, 3L)).isTrue(); // exceeds maxEntries
        assertThat(manager.needsEviction(100L, 2L)).isFalse();

        manager.recordEviction();
        assertThat(manager.getEvictedKeysCount()).isEqualTo(1L);
        assertThat(manager.getJvmHeapUsedBytes()).isPositive();

        manager.reset();
        assertThat(manager.getEstimatedUsedBytes()).isZero();
    }
}
