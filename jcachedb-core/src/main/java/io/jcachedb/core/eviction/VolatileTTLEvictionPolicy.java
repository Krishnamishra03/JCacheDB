package io.jcachedb.core.eviction;

import io.jcachedb.core.storage.CacheEntry;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Eviction policy that picks the expiring (volatile) key with the earliest expiration time.
 * Persistent keys (without expiration) are never selected as victims.
 */
public final class VolatileTTLEvictionPolicy implements EvictionPolicy {

    private record Entry(String key, long expiresAtMillis) {
    }

    private final Map<String, Entry> index = new HashMap<>();
    private final TreeSet<Entry> ordered = new TreeSet<>(
            Comparator.comparingLong(Entry::expiresAtMillis).thenComparing(Entry::key)
    );
    private final ReentrantLock lock = new ReentrantLock();

    @Override
    public String name() {
        return "VOLATILE_TTL";
    }

    @Override
    public void onInsert(String key, long expiresAtMillis) {
        lock.lock();
        try {
            Entry previous = index.remove(key);
            if (previous != null) {
                ordered.remove(previous);
            }
            if (expiresAtMillis != CacheEntry.NO_EXPIRATION) {
                Entry entry = new Entry(key, expiresAtMillis);
                index.put(key, entry);
                ordered.add(entry);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onAccess(String key) {
        // TTL order does not change on read access.
    }

    @Override
    public void onRemove(String key) {
        lock.lock();
        try {
            Entry previous = index.remove(key);
            if (previous != null) {
                ordered.remove(previous);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<String> selectVictim() {
        lock.lock();
        try {
            return ordered.isEmpty() ? Optional.empty() : Optional.of(ordered.first().key());
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void clear() {
        lock.lock();
        try {
            index.clear();
            ordered.clear();
        } finally {
            lock.unlock();
        }
    }
}
