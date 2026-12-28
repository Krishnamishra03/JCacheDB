package io.jcachedb.core.eviction;

import io.jcachedb.core.exception.InvalidArgumentException;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Tracks estimated database memory usage and enforces configured capacity limits.
 *
 * <p>Clearly distinguishes {@link #getEstimatedUsedBytes()} (entry payload + metadata estimates)
 * from {@link #getJvmHeapUsedBytes()} (actual JVM heap consumption reported by {@link Runtime}).
 */
public final class MemoryManager {

    /** Default memory limit: 512 MB. */
    public static final long DEFAULT_MAX_MEMORY_BYTES = 512L * 1024L * 1024L;
    /** Default entry limit: unbounded ({@code Long.MAX_VALUE}). */
    public static final long DEFAULT_MAX_ENTRIES = Long.MAX_VALUE;

    private final long maxMemoryBytes;
    private final long maxEntries;
    private final EvictionPolicy evictionPolicy;
    private final AtomicLong estimatedUsedBytes;
    private final AtomicLong evictedKeysCount;

    /**
     * Creates a memory manager with explicit limits and an eviction policy.
     *
     * @param maxMemoryBytes maximum estimated bytes allowed
     * @param maxEntries     maximum entry count allowed
     * @param evictionPolicy eviction strategy
     */
    public MemoryManager(long maxMemoryBytes, long maxEntries, EvictionPolicy evictionPolicy) {
        if (maxMemoryBytes <= 0) {
            throw new InvalidArgumentException("maxMemoryBytes must be positive");
        }
        if (maxEntries <= 0) {
            throw new InvalidArgumentException("maxEntries must be positive");
        }
        if (evictionPolicy == null) {
            throw new InvalidArgumentException("evictionPolicy must not be null");
        }
        this.maxMemoryBytes = maxMemoryBytes;
        this.maxEntries = maxEntries;
        this.evictionPolicy = evictionPolicy;
        this.estimatedUsedBytes = new AtomicLong(0L);
        this.evictedKeysCount = new AtomicLong(0L);
    }

    /**
     * Checks whether a single entry is too large to ever fit within {@code maxMemoryBytes}.
     *
     * @param entryBytes estimated memory footprint of the entry
     * @return {@code true} if the entry exceeds the total memory ceiling
     */
    public boolean isOversized(long entryBytes) {
        return entryBytes > maxMemoryBytes;
    }

    /**
     * Checks whether inserting/updating an entry requires eviction.
     *
     * @param additionalBytes net byte delta to be added
     * @param nextEntryCount  resulting key count after insertion
     * @return {@code true} if memory or entry limit would be exceeded
     */
    public boolean needsEviction(long additionalBytes, long nextEntryCount) {
        if (nextEntryCount > maxEntries) {
            return true;
        }
        return estimatedUsedBytes.get() + additionalBytes > maxMemoryBytes;
    }

    /**
     * Adds estimated bytes for an inserted or grown entry.
     *
     * @param bytes byte delta (can be negative on shrink/overwrite)
     */
    public void adjustEstimatedBytes(long bytes) {
        estimatedUsedBytes.accumulateAndGet(bytes, (cur, delta) -> Math.max(0L, cur + delta));
    }

    /**
     * Increments the evicted key counter.
     */
    public void recordEviction() {
        evictedKeysCount.incrementAndGet();
    }

    /**
     * Resets tracked estimated memory usage and clears the eviction policy index.
     */
    public void reset() {
        estimatedUsedBytes.set(0L);
        evictionPolicy.clear();
    }

    public long getMaxMemoryBytes() {
        return maxMemoryBytes;
    }

    public long getMaxEntries() {
        return maxEntries;
    }

    public EvictionPolicy getEvictionPolicy() {
        return evictionPolicy;
    }

    public long getEstimatedUsedBytes() {
        return estimatedUsedBytes.get();
    }

    public long getEvictedKeysCount() {
        return evictedKeysCount.get();
    }

    /**
     * Returns actual current JVM heap usage in bytes ({@code totalMemory - freeMemory}).
     *
     * @return actual JVM heap bytes in use
     */
    public long getJvmHeapUsedBytes() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }
}
