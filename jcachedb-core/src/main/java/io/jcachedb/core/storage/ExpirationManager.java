package io.jcachedb.core.storage;

import java.time.Clock;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Tracks expiring keys in an ordered min-heap (earliest expiration first) and executes
 * active background expiration without scanning the entire keyspace.
 *
 * <p>Every scheduled event carries the entry's monotonic {@code version}. When an event
 * fires, the callback removes the key only if the stored entry still has that exact version,
 * preventing stale events from deleting overwritten or persisted keys.
 */
public final class ExpirationManager implements AutoCloseable {

    /** Callback invoked by {@link ExpirationManager} when a scheduled version reaches expiration. */
    @FunctionalInterface
    public interface ExpirationHandler {
        /**
         * Attempts to remove the key if it still matches {@code expectedVersion} and is expired.
         *
         * @param key             key to expire
         * @param expectedVersion entry version recorded when the expiration was scheduled
         * @param nowMillis       current timestamp in epoch milliseconds
         * @return {@code true} if an entry was actually removed, {@code false} if stale or absent
         */
        boolean expireIfMatch(String key, long expectedVersion, long nowMillis);
    }

    private record ExpirationEvent(String key, long version, long expiresAtMillis) {
    }

    private static final int DEFAULT_BATCH_LIMIT = 1_000;
    private static final int COMPACTION_THRESHOLD = 10_000;

    private final Clock clock;
    private final ExpirationHandler handler;
    private final PriorityQueue<ExpirationEvent> minHeap;
    private final ReentrantLock heapLock;
    private final AtomicLong activeExpiredCount;
    private final AtomicLong staleDiscardedCount;
    private ScheduledExecutorService scheduler;

    /**
     * Creates an {@code ExpirationManager} using an injectable clock and expiration callback.
     *
     * @param clock   time source
     * @param handler callback invoked to atomically delete matching expired keys
     */
    public ExpirationManager(Clock clock, ExpirationHandler handler) {
        this.clock = clock;
        this.handler = handler;
        this.minHeap = new PriorityQueue<>(Comparator.comparingLong(ExpirationEvent::expiresAtMillis));
        this.heapLock = new ReentrantLock();
        this.activeExpiredCount = new AtomicLong(0L);
        this.staleDiscardedCount = new AtomicLong(0L);
    }

    /**
     * Starts periodic background active expiration.
     *
     * @param periodMillis interval between sweeps in milliseconds
     */
    public synchronized void startBackgroundSweeper(long periodMillis) {
        if (scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = Thread.ofPlatform().daemon(true).name("jcachedb-expiry-sweeper").unstarted(r);
            return t;
        });
        scheduler.scheduleWithFixedDelay(
                () -> purgeExpired(DEFAULT_BATCH_LIMIT),
                periodMillis,
                periodMillis,
                TimeUnit.MILLISECONDS
        );
    }

    /**
     * Schedules an expiration event for a specific key version.
     *
     * @param key             entry key
     * @param version         monotonic entry version
     * @param expiresAtMillis absolute expiration timestamp in epoch milliseconds
     */
    public void schedule(String key, long version, long expiresAtMillis) {
        if (expiresAtMillis == CacheEntry.NO_EXPIRATION) {
            return;
        }
        heapLock.lock();
        try {
            minHeap.add(new ExpirationEvent(key, version, expiresAtMillis));
        } finally {
            heapLock.unlock();
        }
    }

    /**
     * Drains and processes up to {@code maxEvents} due expiration events.
     *
     * @param maxEvents maximum number of heap pops in this sweep
     * @return number of keys actually removed as expired
     */
    public int purgeExpired(int maxEvents) {
        long now = clock.millis();
        int removed = 0;
        int popped = 0;

        while (popped < maxEvents) {
            ExpirationEvent event;
            heapLock.lock();
            try {
                ExpirationEvent head = minHeap.peek();
                if (head == null || head.expiresAtMillis() > now) {
                    break;
                }
                event = minHeap.poll();
            } finally {
                heapLock.unlock();
            }
            popped++;
            if (handler.expireIfMatch(event.key(), event.version(), now)) {
                removed++;
                activeExpiredCount.incrementAndGet();
            } else {
                staleDiscardedCount.incrementAndGet();
            }
        }
        return removed;
    }

    /**
     * Clears all scheduled expiration events (called on {@code CLEAR} / {@code FLUSHDB}).
     */
    public void clear() {
        heapLock.lock();
        try {
            minHeap.clear();
        } finally {
            heapLock.unlock();
        }
    }

    /**
     * Returns the number of events currently queued in the expiration min-heap.
     *
     * @return queued event count
     */
    public int pendingCount() {
        heapLock.lock();
        try {
            return minHeap.size();
        } finally {
            heapLock.unlock();
        }
    }

    /**
     * Returns whether the pending heap size warrants compaction/pruning.
     *
     * @return {@code true} if pending count exceeds threshold
     */
    public boolean needsCompaction() {
        return pendingCount() >= COMPACTION_THRESHOLD;
    }

    public long getActiveExpiredCount() {
        return activeExpiredCount.get();
    }

    public long getStaleDiscardedCount() {
        return staleDiscardedCount.get();
    }

    @Override
    public synchronized void close() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }
}
