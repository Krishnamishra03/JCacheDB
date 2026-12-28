package io.jcachedb.core.eviction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.locks.ReentrantLock;

/**
 * O(1) random eviction policy using an array list paired with an index map
 * and swap-with-last deletion.
 */
public final class RandomEvictionPolicy implements EvictionPolicy {

    private final List<String> keys = new ArrayList<>();
    private final Map<String, Integer> positions = new HashMap<>();
    private final Random random;
    private final ReentrantLock lock = new ReentrantLock();

    public RandomEvictionPolicy() {
        this(new Random());
    }

    public RandomEvictionPolicy(Random random) {
        this.random = random;
    }

    @Override
    public String name() {
        return "RANDOM";
    }

    @Override
    public void onInsert(String key, long expiresAtMillis) {
        lock.lock();
        try {
            if (positions.containsKey(key)) {
                return;
            }
            positions.put(key, keys.size());
            keys.add(key);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onAccess(String key) {
        // Random policy does not track access order or frequency.
    }

    @Override
    public void onRemove(String key) {
        lock.lock();
        try {
            Integer idx = positions.remove(key);
            if (idx == null) {
                return;
            }
            int lastIdx = keys.size() - 1;
            String lastKey = keys.remove(lastIdx);
            if (idx < lastIdx) {
                keys.set(idx, lastKey);
                positions.put(lastKey, idx);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<String> selectVictim() {
        lock.lock();
        try {
            if (keys.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(keys.get(random.nextInt(keys.size())));
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void clear() {
        lock.lock();
        try {
            keys.clear();
            positions.clear();
        } finally {
            lock.unlock();
        }
    }
}
