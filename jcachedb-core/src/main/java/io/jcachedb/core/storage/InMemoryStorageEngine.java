package io.jcachedb.core.storage;

import io.jcachedb.core.exception.InvalidArgumentException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe, binary-safe in-memory implementation of {@link StorageEngine}
 * backed by a {@link ConcurrentHashMap}.
 *
 * <p>Each write assigns a monotonically increasing entry version to support
 * optimistic concurrency checks and stale-event protection in later phases.
 * Time reads go through an injectable {@link Clock} for deterministic testing.
 */
public class InMemoryStorageEngine implements StorageEngine {

    private static final Logger log = LoggerFactory.getLogger(InMemoryStorageEngine.class);

    private final ConcurrentHashMap<String, CacheEntry> store;
    private final Clock clock;
    private final AtomicLong versionSequence;
    private final ReentrantLock renameLock;
    private final ExpirationManager expirationManager;
    private final AtomicLong lazyExpiredCount;

    /**
     * Creates a new storage engine using the system UTC clock.
     */
    public InMemoryStorageEngine() {
        this(Clock.systemUTC());
    }

    /**
     * Creates a new storage engine with an injectable clock.
     *
     * @param clock time source used for entry timestamps
     */
    public InMemoryStorageEngine(Clock clock) {
        if (clock == null) {
            throw new InvalidArgumentException("Clock must not be null");
        }
        this.store = new ConcurrentHashMap<>();
        this.clock = clock;
        this.versionSequence = new AtomicLong(0L);
        this.renameLock = new ReentrantLock();
        this.lazyExpiredCount = new AtomicLong(0L);
        this.expirationManager = new ExpirationManager(clock, this::expireIfMatch);
    }

    @Override
    public void set(String key, byte[] value) {
        set(key, value, CacheEntry.NO_EXPIRATION);
    }

    @Override
    public void set(String key, byte[] value, long expiresAtMillis) {
        validateKey(key);
        if (value == null) {
            throw new InvalidArgumentException("Value must not be null");
        }
        long now = clock.millis();
        // Assign version strictly inside compute() so concurrent writes to the same key
        // never store an older version after a newer version.
        store.compute(key, (k, existing) -> {
            long version = versionSequence.incrementAndGet();
            CacheEntry entry = new CacheEntry(
                    k,
                    value,
                    DataType.STRING,
                    now,
                    expiresAtMillis,
                    version
            );
            expirationManager.schedule(k, version, expiresAtMillis);
            log.debug("SET key='{}' bytes={} version={} expiresAt={}", k, value.length, version, expiresAtMillis);
            return entry;
        });
    }

    @Override
    public boolean setWithOptions(String key, byte[] value, Long ttlMillis, boolean nx, boolean xx, boolean keepTtl) {
        validateKey(key);
        if (value == null) {
            throw new InvalidArgumentException("Value must not be null");
        }
        if (nx && xx) {
            throw new InvalidArgumentException("NX and XX options are mutually exclusive");
        }
        if (ttlMillis != null && ttlMillis <= 0) {
            throw new InvalidArgumentException("invalid expire time in 'SET' command");
        }
        if (ttlMillis != null && keepTtl) {
            throw new InvalidArgumentException("KEEPTTL cannot be combined with EX or PX");
        }

        long now = clock.millis();
        AtomicBoolean written = new AtomicBoolean(false);
        store.compute(key, (k, existing) -> {
            CacheEntry live = isLive(k, existing, now) ? existing : null;
            if (nx && live != null) {
                return live;
            }
            if (xx && live == null) {
                return null;
            }
            long expiresAt;
            if (keepTtl && live != null) {
                expiresAt = live.getExpiresAtMillis();
            } else if (ttlMillis != null) {
                expiresAt = addMillisSaturated(now, ttlMillis);
            } else {
                expiresAt = CacheEntry.NO_EXPIRATION;
            }
            long version = versionSequence.incrementAndGet();
            written.set(true);
            CacheEntry entry = new CacheEntry(k, value, DataType.STRING, now, expiresAt, version);
            expirationManager.schedule(k, version, expiresAt);
            return entry;
        });
        return written.get();
    }

    @Override
    public Optional<byte[]> get(String key) {
        validateKey(key);
        long now = clock.millis();
        CacheEntry entry = getLiveEntry(key, now);
        if (entry == null) {
            log.debug("GET key='{}' -> NIL", key);
            return Optional.empty();
        }
        entry.recordAccess(now);
        log.debug("GET key='{}' -> {} bytes (freq={})", key, entry.getValueLength(), entry.getAccessFrequency());
        return Optional.of(entry.getValue());
    }

    @Override
    public Optional<byte[]> getAndDelete(String key) {
        validateKey(key);
        long now = clock.millis();
        CacheEntry removed = store.remove(key);
        if (removed == null) {
            return Optional.empty();
        }
        if (removed.isExpired(now)) {
            lazyExpiredCount.incrementAndGet();
            return Optional.empty();
        }
        return Optional.of(removed.getValue());
    }

    @Override
    public boolean delete(String key) {
        validateKey(key);
        long now = clock.millis();
        CacheEntry removed = store.remove(key);
        if (removed == null) {
            return false;
        }
        if (removed.isExpired(now)) {
            lazyExpiredCount.incrementAndGet();
            return false;
        }
        log.debug("DEL key='{}' -> 1", key);
        return true;
    }

    @Override
    public boolean exists(String key) {
        validateKey(key);
        return getLiveEntry(key, clock.millis()) != null;
    }

    @Override
    public int size() {
        return store.size();
    }

    @Override
    public void clear() {
        store.clear();
        expirationManager.clear();
        log.debug("CLEAR executed; store is now empty");
    }

    @Override
    public Optional<CacheEntry> getEntry(String key) {
        validateKey(key);
        return Optional.ofNullable(getLiveEntry(key, clock.millis()));
    }

    @Override
    public boolean setIfAbsent(String key, byte[] value) {
        return setWithOptions(key, value, null, true, false, false);
    }

    @Override
    public Optional<byte[]> getAndSet(String key, byte[] value) {
        validateKey(key);
        if (value == null) {
            throw new InvalidArgumentException("Value must not be null");
        }
        long now = clock.millis();
        AtomicReference<byte[]> previousValue = new AtomicReference<>();
        store.compute(key, (k, existing) -> {
            if (isLive(k, existing, now)) {
                previousValue.set(existing.getValue());
            }
            long version = versionSequence.incrementAndGet();
            return new CacheEntry(k, value, DataType.STRING, now, CacheEntry.NO_EXPIRATION, version);
        });
        return Optional.ofNullable(previousValue.get());
    }

    @Override
    public int append(String key, byte[] suffix) {
        validateKey(key);
        if (suffix == null) {
            throw new InvalidArgumentException("Suffix must not be null");
        }
        AtomicInteger newLength = new AtomicInteger();
        store.compute(key, (k, existing) -> {
            long now = clock.millis();
            long version = versionSequence.incrementAndGet();
            CacheEntry live = isLive(k, existing, now) ? existing : null;
            if (live == null) {
                newLength.set(suffix.length);
                return new CacheEntry(k, suffix, DataType.STRING, now, CacheEntry.NO_EXPIRATION, version);
            }
            byte[] oldBytes = live.getValue();
            byte[] combined = new byte[oldBytes.length + suffix.length];
            System.arraycopy(oldBytes, 0, combined, 0, oldBytes.length);
            System.arraycopy(suffix, 0, combined, oldBytes.length, suffix.length);
            newLength.set(combined.length);
            CacheEntry updated = new CacheEntry(k, combined, DataType.STRING, now, live.getExpiresAtMillis(), version);
            expirationManager.schedule(k, version, live.getExpiresAtMillis());
            return updated;
        });
        return newLength.get();
    }

    @Override
    public long incrementBy(String key, long delta) {
        validateKey(key);
        AtomicLong updatedValue = new AtomicLong();
        store.compute(key, (k, existing) -> {
            long now = clock.millis();
            CacheEntry live = isLive(k, existing, now) ? existing : null;
            long current = 0L;
            long expiresAt = CacheEntry.NO_EXPIRATION;
            if (live != null) {
                String text = live.getValueAsString();
                try {
                    current = Long.parseLong(text);
                } catch (NumberFormatException e) {
                    throw new InvalidArgumentException("value is not an integer or out of range");
                }
                expiresAt = live.getExpiresAtMillis();
            }
            long next;
            try {
                next = Math.addExact(current, delta);
            } catch (ArithmeticException e) {
                throw new InvalidArgumentException("increment or decrement would overflow");
            }
            updatedValue.set(next);
            byte[] bytes = Long.toString(next).getBytes(StandardCharsets.UTF_8);
            long version = versionSequence.incrementAndGet();
            CacheEntry updated = new CacheEntry(k, bytes, DataType.STRING, now, expiresAt, version);
            expirationManager.schedule(k, version, expiresAt);
            return updated;
        });
        return updatedValue.get();
    }

    @Override
    public void rename(String sourceKey, String targetKey) {
        validateKey(sourceKey);
        validateKey(targetKey);
        renameLock.lock();
        try {
            long now = clock.millis();
            if (sourceKey.equals(targetKey)) {
                if (getLiveEntry(sourceKey, now) == null) {
                    throw new InvalidArgumentException("no such key");
                }
                return;
            }
            CacheEntry source = store.remove(sourceKey);
            if (!isLive(sourceKey, source, now)) {
                throw new InvalidArgumentException("no such key");
            }
            long version = versionSequence.incrementAndGet();
            CacheEntry moved = new CacheEntry(
                    targetKey,
                    source.getValue(),
                    source.getDataType(),
                    now,
                    source.getExpiresAtMillis(),
                    version
            );
            store.put(targetKey, moved);
            expirationManager.schedule(targetKey, version, source.getExpiresAtMillis());
            log.debug("RENAME '{}' -> '{}'", sourceKey, targetKey);
        } finally {
            renameLock.unlock();
        }
    }

    @Override
    public boolean expire(String key, long ttlMillis) {
        validateKey(key);
        long now = clock.millis();
        if (ttlMillis <= 0) {
            return delete(key);
        }
        AtomicBoolean updated = new AtomicBoolean(false);
        store.computeIfPresent(key, (k, existing) -> {
            if (!isLive(k, existing, now)) {
                return null;
            }
            long expiresAt = addMillisSaturated(now, ttlMillis);
            long version = versionSequence.incrementAndGet();
            updated.set(true);
            CacheEntry entry = new CacheEntry(k, existing.getValue(), existing.getDataType(), now, expiresAt, version);
            expirationManager.schedule(k, version, expiresAt);
            return entry;
        });
        return updated.get();
    }

    @Override
    public boolean persist(String key) {
        validateKey(key);
        long now = clock.millis();
        AtomicBoolean persisted = new AtomicBoolean(false);
        store.computeIfPresent(key, (k, existing) -> {
            if (!isLive(k, existing, now)) {
                return null;
            }
            if (existing.getExpiresAtMillis() == CacheEntry.NO_EXPIRATION) {
                return existing;
            }
            long version = versionSequence.incrementAndGet();
            persisted.set(true);
            return new CacheEntry(k, existing.getValue(), existing.getDataType(), now, CacheEntry.NO_EXPIRATION, version);
        });
        return persisted.get();
    }

    @Override
    public long ttlMillis(String key) {
        validateKey(key);
        long now = clock.millis();
        CacheEntry entry = getLiveEntry(key, now);
        if (entry == null) {
            return -2L;
        }
        if (entry.getExpiresAtMillis() == CacheEntry.NO_EXPIRATION) {
            return -1L;
        }
        return Math.max(0L, entry.getExpiresAtMillis() - now);
    }

    @Override
    public int purgeExpired(int maxEvents) {
        return expirationManager.purgeExpired(maxEvents);
    }

    @Override
    public long getExpiredKeysCount() {
        return lazyExpiredCount.get() + expirationManager.getActiveExpiredCount();
    }

    public ExpirationManager getExpirationManager() {
        return expirationManager;
    }

    private CacheEntry getLiveEntry(String key, long nowMillis) {
        CacheEntry entry = store.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.isExpired(nowMillis)) {
            if (expireIfMatch(key, entry.getVersion(), nowMillis)) {
                lazyExpiredCount.incrementAndGet();
            }
            return null;
        }
        return entry;
    }

    private boolean isLive(String key, CacheEntry entry, long nowMillis) {
        if (entry == null) {
            return false;
        }
        if (entry.isExpired(nowMillis)) {
            lazyExpiredCount.incrementAndGet();
            return false;
        }
        return true;
    }

    private boolean expireIfMatch(String key, long expectedVersion, long nowMillis) {
        AtomicBoolean removed = new AtomicBoolean(false);
        store.computeIfPresent(key, (k, existing) -> {
            if (existing.getVersion() == expectedVersion && existing.isExpired(nowMillis)) {
                removed.set(true);
                return null;
            }
            return existing;
        });
        return removed.get();
    }

    private static long addMillisSaturated(long nowMillis, long ttlMillis) {
        try {
            return Math.addExact(nowMillis, ttlMillis);
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    /**
     * Returns the current monotonic write version counter.
     *
     * @return latest assigned entry version, or 0 if no writes have occurred
     */
    public long getCurrentVersion() {
        return versionSequence.get();
    }

    /**
     * Captures a consistent copy of all currently live (non-expired) entries
     * for persistence snapshotting or AOF compaction.
     *
     * @return map of live keys to their {@link CacheEntry} snapshots
     */
    public Map<String, CacheEntry> snapshotLiveEntries() {
        long now = clock.millis();
        Map<String, CacheEntry> snapshot = new LinkedHashMap<>();
        for (Map.Entry<String, CacheEntry> e : store.entrySet()) {
            CacheEntry entry = e.getValue();
            if (!entry.isExpired(now)) {
                snapshot.put(e.getKey(), entry);
            }
        }
        return snapshot;
    }

    private static void validateKey(String key) {
        if (key == null || key.isEmpty()) {
            throw new InvalidArgumentException("Key must not be null or empty");
        }
    }
}
