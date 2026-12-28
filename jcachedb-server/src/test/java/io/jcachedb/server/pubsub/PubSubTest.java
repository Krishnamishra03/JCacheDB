package io.jcachedb.server.pubsub;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PubSubTest {

    @Test
    void shouldDeliverMessagesHandleSlowSubscribersAndCleanupOnDisconnect() {
        PubSubManager manager = new PubSubManager();
        Subscriber fast = new Subscriber("fast", 10);
        Subscriber slow = new Subscriber("slow", 1);

        manager.subscribe(fast, "orders");
        manager.subscribe(slow, "orders");
        assertThat(manager.getSubscriberCount("orders")).isEqualTo(2);

        assertThat(manager.publish("orders", "order-1")).isEqualTo(2);
        // Slow subscriber queue (cap 1) is now full -> drops second message cleanly
        assertThat(manager.publish("orders", "order-2")).isEqualTo(1);
        assertThat(slow.getDroppedCount()).isEqualTo(1L);
        assertThat(fast.poll().payload()).isEqualTo("order-1");
        assertThat(fast.poll().payload()).isEqualTo("order-2");

        manager.disconnect("slow");
        manager.disconnect("fast");
        assertThat(manager.getActiveChannels()).isEmpty();
        assertThat(manager.getPublishedMessages()).isEqualTo(2L);
    }
}
