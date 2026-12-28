package io.jcachedb.core.eviction;

import java.util.Optional;

/**
 * Contract for cache eviction policies that decide which key to remove when
 * memory or entry-count limits are reached.
 *
 * <p>Implementations must be thread-safe.
 */
public interface EvictionPolicy {

    /**
     * Policy name (e.g. {@code LRU}, {@code LFU}, {@code RANDOM}, {@code VOLATILE_TTL}, {@code NO_EVICTION}).
     *
     * @return canonical policy name
     */
    String name();

    /**
     * Records insertion or update of a key.
     *
     * @param key             entry key
     * @param expiresAtMillis absolute expiration timestamp in epoch ms, or {@code -1} if persistent
     */
    void onInsert(String key, long expiresAtMillis);

    /**
     * Records a read/access of an existing key.
     *
     * @param key entry key
     */
    void onAccess(String key);

    /**
     * Removes a key from the eviction index.
     *
     * @param key entry key
     */
    void onRemove(String key);

    /**
     * Selects the next victim key to evict without removing it from the index.
     *
     * @return victim key, or empty if no candidate is eligible
     */
    Optional<String> selectVictim();

    /**
     * Clears all internal eviction tracking structures.
     */
    void clear();
}
