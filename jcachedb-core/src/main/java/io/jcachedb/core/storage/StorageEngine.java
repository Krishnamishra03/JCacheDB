package io.jcachedb.core.storage;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Core contract for JCacheDB's in-memory key-value storage engine.
 *
 * <p>Implementations must be thread-safe and binary-safe. This interface has
 * zero dependencies on networking, protocol parsing, HTTP, or Spring.
 */
public interface StorageEngine {

    /**
     * Stores or overwrites a binary-safe value under the given key.
     *
     * @param key   non-null, non-empty key
     * @param value non-null binary value (defensively copied)
     */
    void set(String key, byte[] value);

    /**
     * Stores or overwrites a UTF-8 string value under the given key.
     *
     * @param key   non-null, non-empty key
     * @param value non-null string value
     */
    default void set(String key, String value) {
        if (value == null) {
            throw new io.jcachedb.core.exception.InvalidArgumentException("Value must not be null");
        }
        set(key, value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Retrieves a defensive copy of the binary value associated with the given key.
     *
     * @param key non-null, non-empty key
     * @return an {@link Optional} containing the value bytes, or empty if absent
     */
    Optional<byte[]> get(String key);

    /**
     * Retrieves the value associated with the given key decoded as UTF-8 text.
     *
     * @param key non-null, non-empty key
     * @return an {@link Optional} containing the string value, or empty if absent
     */
    default Optional<String> getString(String key) {
        return get(key).map(bytes -> new String(bytes, StandardCharsets.UTF_8));
    }

    /**
     * Removes the entry for the given key if present.
     *
     * @param key non-null, non-empty key
     * @return {@code true} if an entry was removed, {@code false} if the key did not exist
     */
    boolean delete(String key);

    /**
     * Checks whether the given key currently exists in the store.
     *
     * @param key non-null, non-empty key
     * @return {@code true} if present, {@code false} otherwise
     */
    boolean exists(String key);

    /**
     * Returns the number of keys currently stored.
     *
     * @return current key count
     */
    int size();

    /**
     * Removes all entries from the store.
     */
    void clear();

    /**
     * Returns the underlying {@link CacheEntry} metadata wrapper for the given key.
     *
     * @param key non-null, non-empty key
     * @return an {@link Optional} containing the entry if present
     */
    Optional<CacheEntry> getEntry(String key);

    /**
     * Stores a value only if the key does not already exist (atomic {@code SETNX}).
     *
     * @param key   non-null, non-empty key
     * @param value non-null binary value
     * @return {@code true} if the key was inserted, {@code false} if it already existed
     */
    boolean setIfAbsent(String key, byte[] value);

    /**
     * Atomically replaces the value of {@code key} and returns the previous value, if any.
     *
     * @param key   non-null, non-empty key
     * @param value non-null binary value
     * @return previous value bytes, or empty if the key did not exist
     */
    Optional<byte[]> getAndSet(String key, byte[] value);

    /**
     * Atomically appends {@code suffix} bytes to the existing value of {@code key},
     * creating the key with {@code suffix} if it does not exist.
     *
     * @param key    non-null, non-empty key
     * @param suffix non-null bytes to append
     * @return new byte length of the stored value
     */
    int append(String key, byte[] suffix);

    /**
     * Atomically parses the stored value as a base-10 64-bit signed integer,
     * adds {@code delta}, stores the updated decimal string, and returns the new value.
     * Missing keys are treated as {@code 0}.
     *
     * @param key   non-null, non-empty key
     * @param delta signed increment (negative values decrement)
     * @return updated integer value
     * @throws io.jcachedb.core.exception.InvalidArgumentException if the stored value is not a valid integer or overflows
     */
    long incrementBy(String key, long delta);

    /**
     * Renames {@code sourceKey} to {@code targetKey} if {@code sourceKey} exists.
     *
     * @param sourceKey existing key name
     * @param targetKey destination key name
     * @throws io.jcachedb.core.exception.InvalidArgumentException if {@code sourceKey} does not exist
     */
    void rename(String sourceKey, String targetKey);

    /**
     * Stores or overwrites a value with an absolute expiration timestamp in epoch milliseconds
     * (or {@link CacheEntry#NO_EXPIRATION} for no expiry).
     *
     * @param key             non-null, non-empty key
     * @param value           non-null binary value
     * @param expiresAtMillis absolute expiration timestamp in epoch ms
     */
    void set(String key, byte[] value, long expiresAtMillis);

    /**
     * Stores a value with Redis-style conditional and expiration options.
     *
     * @param key       non-null, non-empty key
     * @param value     non-null binary value
     * @param ttlMillis relative TTL in milliseconds, or {@code null} to omit
     * @param nx        only set if key does not exist
     * @param xx        only set if key already exists
     * @param keepTtl   retain existing key's TTL if overwriting
     * @return {@code true} if the key was written, {@code false} if skipped due to NX/XX
     */
    boolean setWithOptions(String key, byte[] value, Long ttlMillis, boolean nx, boolean xx, boolean keepTtl);

    /**
     * Atomically gets the current value and deletes the key (respecting expiration).
     *
     * @param key non-null, non-empty key
     * @return previous value bytes, or empty if absent or expired
     */
    Optional<byte[]> getAndDelete(String key);

    /**
     * Sets a relative expiration timeout in milliseconds on an existing key.
     * Non-positive {@code ttlMillis} deletes the key immediately.
     *
     * @param key       target key
     * @param ttlMillis relative TTL in milliseconds
     * @return {@code true} if the key existed and was updated/deleted, {@code false} otherwise
     */
    boolean expire(String key, long ttlMillis);

    /**
     * Removes any expiration timeout from an existing key.
     *
     * @param key target key
     * @return {@code true} if an expiration was removed, {@code false} if missing or persistent
     */
    boolean persist(String key);

    /**
     * Returns the remaining time-to-live in milliseconds:
     * {@code -2} if the key does not exist (or is expired),
     * {@code -1} if the key exists with no expiration,
     * otherwise remaining milliseconds ({@code >= 0}).
     *
     * @param key target key
     * @return remaining TTL in milliseconds or sentinel {@code -1}/{@code -2}
     */
    long ttlMillis(String key);

    /**
     * Runs active expiration for up to {@code maxEvents} due entries.
     *
     * @param maxEvents maximum heap events to inspect
     * @return number of expired keys removed
     */
    int purgeExpired(int maxEvents);

    /**
     * Returns total keys removed due to expiration (lazy + active).
     *
     * @return cumulative expired key count
     */
    long getExpiredKeysCount();
}
