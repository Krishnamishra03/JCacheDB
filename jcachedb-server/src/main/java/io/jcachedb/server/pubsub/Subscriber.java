package io.jcachedb.server.pubsub;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Represents a subscribed client with a bounded delivery queue to protect
 * the server from slow subscribers.
 */
public final class Subscriber {

    public record PubSubMessage(String channel, String payload, long timestampMillis) {
    }

    private final String id;
    private final BlockingQueue<PubSubMessage> queue;
    private final AtomicLong deliveredCount = new AtomicLong(0L);
    private final AtomicLong droppedCount = new AtomicLong(0L);

    public Subscriber(String id, int maxQueueCapacity) {
        this.id = id;
        this.queue = new ArrayBlockingQueue<>(maxQueueCapacity);
    }

    public String getId() {
        return id;
    }

    /**
     * Attempts non-blocking enqueue of a message; increments {@code droppedCount} if full.
     *
     * @param message message to deliver
     * @return {@code true} if queued, {@code false} if dropped due to backpressure
     */
    public boolean offer(PubSubMessage message) {
        boolean accepted = queue.offer(message);
        if (accepted) {
            deliveredCount.incrementAndGet();
        } else {
            droppedCount.incrementAndGet();
        }
        return accepted;
    }

    public PubSubMessage poll() {
        return queue.poll();
    }

    public int pendingCount() {
        return queue.size();
    }

    public long getDeliveredCount() {
        return deliveredCount.get();
    }

    public long getDroppedCount() {
        return droppedCount.get();
    }
}
