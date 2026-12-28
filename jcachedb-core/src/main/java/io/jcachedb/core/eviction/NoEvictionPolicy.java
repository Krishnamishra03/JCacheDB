package io.jcachedb.core.eviction;

import java.util.Optional;

/**
 * Policy that disables eviction completely; writes fail cleanly when limits are reached.
 */
public final class NoEvictionPolicy implements EvictionPolicy {

    public static final NoEvictionPolicy INSTANCE = new NoEvictionPolicy();

    @Override
    public String name() {
        return "NO_EVICTION";
    }

    @Override
    public void onInsert(String key, long expiresAtMillis) {
        // No tracking required.
    }

    @Override
    public void onAccess(String key) {
        // No tracking required.
    }

    @Override
    public void onRemove(String key) {
        // No tracking required.
    }

    @Override
    public Optional<String> selectVictim() {
        return Optional.empty();
    }

    @Override
    public void clear() {
        // Nothing to clear.
    }
}
