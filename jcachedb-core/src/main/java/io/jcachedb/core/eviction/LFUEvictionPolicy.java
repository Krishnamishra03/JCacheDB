package io.jcachedb.core.eviction;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manual O(1) Least Frequently Used (LFU) eviction policy using a key-to-frequency map,
 * frequency buckets backed by {@link LinkedHashSet}, and a tracked {@code minFrequency}.
 *
 * <p>Ties among keys with identical access frequency are broken in LRU order
 * (the oldest key in the {@code minFrequency} bucket is evicted first).
 */
public final class LFUEvictionPolicy implements EvictionPolicy {

    private final Map<String, Integer> keyFrequencies = new HashMap<>();
    private final Map<Integer, LinkedHashSet<String>> buckets = new HashMap<>();
    private final ReentrantLock lock = new ReentrantLock();
    private int minFrequency = 0;

    @Override
    public String name() {
        return "LFU";
    }

    @Override
    public void onInsert(String key, long expiresAtMillis) {
        lock.lock();
        try {
            if (keyFrequencies.containsKey(key)) {
                incrementFrequency(key);
                return;
            }
            keyFrequencies.put(key, 1);
            buckets.computeIfAbsent(1, k -> new LinkedHashSet<>()).add(key);
            minFrequency = 1;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onAccess(String key) {
        lock.lock();
        try {
            if (keyFrequencies.containsKey(key)) {
                incrementFrequency(key);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onRemove(String key) {
        lock.lock();
        try {
            Integer freq = keyFrequencies.remove(key);
            if (freq == null) {
                return;
            }
            LinkedHashSet<String> bucket = buckets.get(freq);
            if (bucket != null) {
                bucket.remove(key);
                if (bucket.isEmpty()) {
                    buckets.remove(freq);
                    if (minFrequency == freq) {
                        minFrequency = keyFrequencies.isEmpty() ? 0 : findNextMinFrequency();
                    }
                }
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<String> selectVictim() {
        lock.lock();
        try {
            if (keyFrequencies.isEmpty()) {
                return Optional.empty();
            }
            LinkedHashSet<String> bucket = buckets.get(minFrequency);
            if (bucket == null || bucket.isEmpty()) {
                return Optional.empty();
            }
            Iterator<String> it = bucket.iterator();
            return it.hasNext() ? Optional.of(it.next()) : Optional.empty();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void clear() {
        lock.lock();
        try {
            keyFrequencies.clear();
            buckets.clear();
            minFrequency = 0;
        } finally {
            lock.unlock();
        }
    }

    private void incrementFrequency(String key) {
        int oldFreq = keyFrequencies.get(key);
        int newFreq = oldFreq + 1;
        keyFrequencies.put(key, newFreq);

        LinkedHashSet<String> oldBucket = buckets.get(oldFreq);
        oldBucket.remove(key);
        if (oldBucket.isEmpty()) {
            buckets.remove(oldFreq);
            if (minFrequency == oldFreq) {
                minFrequency = newFreq;
            }
        }
        buckets.computeIfAbsent(newFreq, k -> new LinkedHashSet<>()).add(key);
    }

    private int findNextMinFrequency() {
        int next = Integer.MAX_VALUE;
        for (int freq : buckets.keySet()) {
            if (freq < next) {
                next = freq;
            }
        }
        return next == Integer.MAX_VALUE ? 0 : next;
    }
}
