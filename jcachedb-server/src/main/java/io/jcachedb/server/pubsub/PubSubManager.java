package io.jcachedb.server.pubsub;

import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Manages Pub/Sub channels, concurrent message fan-out, subscriber cleanup,
 * and delivery metrics.
 *
 * <p>Delivery semantics: at-most-once. Messages published while a subscriber is
 * disconnected or whose bounded queue is full are dropped rather than causing OOM.
 */
public final class PubSubManager {

    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Subscriber>> channels = new ConcurrentHashMap<>();
    private final AtomicLong publishedMessages = new AtomicLong(0L);

    /**
     * Subscribes {@code subscriber} to one or more channels.
     *
     * @param subscriber  target subscriber
     * @param channelName channel name
     */
    public void subscribe(Subscriber subscriber, String channelName) {
        channels.computeIfAbsent(channelName, k -> new ConcurrentHashMap<>())
                .put(subscriber.getId(), subscriber);
    }

    /**
     * Unsubscribes {@code subscriber} from the given channel and removes empty channels.
     *
     * @param subscriberId subscriber identifier
     * @param channelName  channel name
     */
    public void unsubscribe(String subscriberId, String channelName) {
        channels.computeIfPresent(channelName, (name, subs) -> {
            subs.remove(subscriberId);
            return subs.isEmpty() ? null : subs;
        });
    }

    /**
     * Removes a disconnected subscriber from every channel.
     *
     * @param subscriberId subscriber identifier
     */
    public void disconnect(String subscriberId) {
        for (String channelName : Set.copyOf(channels.keySet())) {
            unsubscribe(subscriberId, channelName);
        }
    }

    /**
     * Publishes a message to all subscribers of {@code channelName}.
     *
     * @param channelName target channel
     * @param payload     message payload
     * @return number of subscribers that accepted the message into their bounded queue
     */
    public int publish(String channelName, String payload) {
        publishedMessages.incrementAndGet();
        ConcurrentHashMap<String, Subscriber> subs = channels.get(channelName);
        if (subs == null || subs.isEmpty()) {
            return 0;
        }
        Subscriber.PubSubMessage msg = new Subscriber.PubSubMessage(
                channelName, payload, System.currentTimeMillis());
        int accepted = 0;
        for (Subscriber sub : subs.values()) {
            if (sub.offer(msg)) {
                accepted++;
            }
        }
        return accepted;
    }

    public Collection<String> getActiveChannels() {
        return Collections.unmodifiableSet(channels.keySet());
    }

    public int getSubscriberCount(String channelName) {
        ConcurrentHashMap<String, Subscriber> subs = channels.get(channelName);
        return subs == null ? 0 : subs.size();
    }

    public int getTotalSubscriptions() {
        return channels.values().stream().mapToInt(ConcurrentHashMap::size).sum();
    }

    public long getPublishedMessages() {
        return publishedMessages.get();
    }
}
