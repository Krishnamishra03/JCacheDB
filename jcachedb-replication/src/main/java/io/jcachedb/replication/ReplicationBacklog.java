package io.jcachedb.replication;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Bounded circular replication backlog supporting incremental (partial) resynchronization
 * when a replica reconnects within the retained offset window.
 */
public final class ReplicationBacklog {

    public record ReplicationEvent(long offset, String command, String key, String value) {
    }

    private final int maxEvents;
    private final Deque<ReplicationEvent> buffer;
    private final AtomicLong currentOffset = new AtomicLong(0L);
    private final ReentrantLock lock = new ReentrantLock();

    public ReplicationBacklog(int maxEvents) {
        this.maxEvents = maxEvents;
        this.buffer = new ArrayDeque<>(Math.min(maxEvents, 256));
    }

    /**
     * Appends a new mutation event and advances the primary replication offset.
     *
     * @param command mutation command name
     * @param key     target key
     * @param value   value payload (may be {@code null} for deletes)
     * @return assigned replication offset
     */
    public long append(String command, String key, String value) {
        lock.lock();
        try {
            long next = currentOffset.incrementAndGet();
            if (buffer.size() >= maxEvents) {
                buffer.removeFirst();
            }
            buffer.addLast(new ReplicationEvent(next, command, key, value));
            return next;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns all retained events strictly after {@code fromOffset}, or empty if
     * the requested offset fell out of the backlog window (requiring a full sync).
     *
     * @param fromOffset last offset confirmed by the replica
     * @return incremental events or empty if full sync is required
     */
    public Optional<List<ReplicationEvent>> readSince(long fromOffset) {
        lock.lock();
        try {
            if (fromOffset == currentOffset.get()) {
                return Optional.of(List.of());
            }
            if (buffer.isEmpty()) {
                return Optional.empty();
            }
            long oldestRetained = buffer.peekFirst().offset();
            if (fromOffset < oldestRetained - 1) {
                return Optional.empty();
            }
            List<ReplicationEvent> delta = new ArrayList<>();
            for (ReplicationEvent event : buffer) {
                if (event.offset() > fromOffset) {
                    delta.add(event);
                }
            }
            return Optional.of(delta);
        } finally {
            lock.unlock();
        }
    }

    public long getCurrentOffset() {
        return currentOffset.get();
    }
}
