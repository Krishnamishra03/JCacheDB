package io.jcachedb.core.storage;

import io.jcachedb.core.exception.InvalidArgumentException;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Represents a single value and its metadata inside the JCacheDB storage engine.
 *
 * <p>Binary-safe values are defensively copied on construction and on every read
 * so external mutation of caller byte arrays cannot corrupt stored state.
 * Access timestamps and frequencies use lock-free atomics for thread safety.
 */
public final class CacheEntry {

    /** Sentinel value indicating that an entry has no expiration time. */
    public static final long NO_EXPIRATION = -1L;

    /** Approximate JVM object and ConcurrentHashMap.Node overhead per entry (64-bit compressed oops). */
    private static final long ESTIMATED_ENTRY_OVERHEAD_BYTES = 128L;

    private final byte[] value;
    private final DataType dataType;
    private final long createdAtMillis;
    private final AtomicLong lastAccessAtMillis;
    private final long expiresAtMillis;
    private final AtomicLong accessFrequency;
    private final long estimatedMemoryBytes;
    private final long version;

    /**
     * Constructs a new {@code CacheEntry} with defensive copying of the value array.
     *
     * @param key             entry key, used to estimate total memory usage
     * @param value           binary-safe value payload (must not be {@code null})
     * @param dataType        data type of this entry (must not be {@code null})
     * @param createdAtMillis creation timestamp in epoch milliseconds
     * @param expiresAtMillis expiration timestamp in epoch milliseconds, or {@link #NO_EXPIRATION}
     * @param version         monotonically increasing entry version assigned by the storage engine
     */
    public CacheEntry(
            String key,
            byte[] value,
            DataType dataType,
            long createdAtMillis,
            long expiresAtMillis,
            long version
    ) {
        if (key == null || key.isEmpty()) {
            throw new InvalidArgumentException("Key must not be null or empty");
        }
        if (value == null) {
            throw new InvalidArgumentException("Value must not be null");
        }
        if (dataType == null) {
            throw new InvalidArgumentException("DataType must not be null");
        }
        this.value = Arrays.copyOf(value, value.length);
        this.dataType = dataType;
        this.createdAtMillis = createdAtMillis;
        this.lastAccessAtMillis = new AtomicLong(createdAtMillis);
        this.expiresAtMillis = expiresAtMillis;
        this.accessFrequency = new AtomicLong(1L);
        this.estimatedMemoryBytes = estimateMemoryBytes(key, this.value);
        this.version = version;
    }

    /**
     * Returns a defensive copy of the stored value bytes.
     *
     * @return new byte array containing the stored value
     */
    public byte[] getValue() {
        return Arrays.copyOf(value, value.length);
    }

    /**
     * Returns the stored value decoded as UTF-8 text.
     *
     * @return UTF-8 string representation of the value
     */
    public String getValueAsString() {
        return new String(value, StandardCharsets.UTF_8);
    }

    /**
     * Returns the length of the stored value in bytes without copying.
     *
     * @return byte length of the value
     */
    public int getValueLength() {
        return value.length;
    }

    /**
     * Returns the data type of this entry.
     *
     * @return entry data type
     */
    public DataType getDataType() {
        return dataType;
    }

    /**
     * Returns the creation timestamp in epoch milliseconds.
     *
     * @return creation timestamp
     */
    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    /**
     * Returns the last recorded access timestamp in epoch milliseconds.
     *
     * @return last access timestamp
     */
    public long getLastAccessAtMillis() {
        return lastAccessAtMillis.get();
    }

    /**
     * Returns the expiration timestamp in epoch milliseconds, or {@link #NO_EXPIRATION} if persistent.
     *
     * @return expiration timestamp or {@link #NO_EXPIRATION}
     */
    public long getExpiresAtMillis() {
        return expiresAtMillis;
    }

    /**
     * Returns {@code true} if this entry is expired relative to {@code nowMillis}.
     *
     * @param nowMillis current time in epoch milliseconds
     * @return {@code true} if expired, {@code false} otherwise
     */
    public boolean isExpired(long nowMillis) {
        return expiresAtMillis != NO_EXPIRATION && nowMillis >= expiresAtMillis;
    }

    /**
     * Returns the number of times this entry has been created or accessed.
     *
     * @return access frequency count
     */
    public long getAccessFrequency() {
        return accessFrequency.get();
    }

    /**
     * Returns the estimated memory footprint in bytes (key + value + object overhead).
     *
     * <p>This is an approximation for capacity management, not an exact JVM heap measurement.
     *
     * @return estimated bytes consumed
     */
    public long getEstimatedMemoryBytes() {
        return estimatedMemoryBytes;
    }

    /**
     * Returns the monotonically increasing version assigned when this entry was written.
     *
     * @return entry version
     */
    public long getVersion() {
        return version;
    }

    /**
     * Updates the last access timestamp and increments the access frequency.
     *
     * @param nowMillis current time in epoch milliseconds
     */
    public void recordAccess(long nowMillis) {
        lastAccessAtMillis.accumulateAndGet(nowMillis, Math::max);
        accessFrequency.incrementAndGet();
    }

    private static long estimateMemoryBytes(String key, byte[] value) {
        long keyBytes = key.getBytes(StandardCharsets.UTF_8).length;
        return ESTIMATED_ENTRY_OVERHEAD_BYTES + keyBytes + value.length;
    }
}
