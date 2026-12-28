package io.jcachedb.replication;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ReplicationTest {

    @Test
    void shouldSupportIncrementalSyncFullSyncFallbackLagAndHeartbeatTimeout() {
        ReplicationManager primary = new ReplicationManager(ReplicationManager.Role.PRIMARY, 3);
        primary.registerReplica("r1", "127.0.0.1:7380", 1_000L);

        assertThat(primary.isReadOnly()).isFalse();
        assertThat(primary.recordPrimaryWrite("SET", "k1", "v1")).isEqualTo(1L);
        assertThat(primary.recordPrimaryWrite("SET", "k2", "v2")).isEqualTo(2L);

        // Incremental catch-up from offset 1 succeeds
        Optional<List<ReplicationBacklog.ReplicationEvent>> delta = primary.syncFrom(1L);
        assertThat(delta).isPresent();
        assertThat(delta.get()).extracting(ReplicationBacklog.ReplicationEvent::key).containsExactly("k2");

        // Heartbeat updates ack offset and lag
        primary.recordHeartbeat("r1", 2L, 1_500L);
        ReplicationManager.ReplicaInfo r1 = primary.getReplicas().iterator().next();
        assertThat(r1.lag(primary.getPrimaryOffset())).isZero();
        assertThat(r1.online()).isTrue();

        // Overflow backlog (capacity 3): offset 0 falls out -> full sync required (empty)
        primary.recordPrimaryWrite("SET", "k3", "v3");
        primary.recordPrimaryWrite("SET", "k4", "v4");
        primary.recordPrimaryWrite("SET", "k5", "v5");
        assertThat(primary.syncFrom(0L)).isEmpty();
        assertThat(primary.syncFrom(3L)).isPresent();

        // Heartbeat timeout marks replica offline
        primary.markStaleReplicasOffline(10_000L, 5_000L);
        assertThat(primary.getReplicas().iterator().next().online()).isFalse();

        // Replica role is read-only
        ReplicationManager replica = new ReplicationManager(ReplicationManager.Role.REPLICA, 10);
        assertThat(replica.isReadOnly()).isTrue();
    }
}
