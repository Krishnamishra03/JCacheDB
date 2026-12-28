package io.jcachedb.replication;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks primary-replica synchronization state, replication offsets, lag,
 * heartbeats, and full vs. incremental sync decisions.
 *
 * <p>Uses asynchronous replication semantics: acknowledged primary writes may be lost
 * if the primary fails before the replica receives and applies them.
 */
public final class ReplicationManager {

    public enum Role {
        PRIMARY,
        REPLICA
    }

    public record ReplicaInfo(
            String replicaId,
            String address,
            long acknowledgedOffset,
            long lastHeartbeatMillis,
            boolean online
    ) {
        public long lag(long primaryOffset) {
            return Math.max(0L, primaryOffset - acknowledgedOffset);
        }
    }

    private final Role role;
    private final boolean readOnly;
    private final ReplicationBacklog backlog;
    private final ConcurrentHashMap<String, ReplicaInfo> replicas = new ConcurrentHashMap<>();

    public ReplicationManager(Role role, int backlogCapacity) {
        this.role = role;
        this.readOnly = (role == Role.REPLICA);
        this.backlog = new ReplicationBacklog(backlogCapacity);
    }

    public Role getRole() {
        return role;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public long recordPrimaryWrite(String command, String key, String value) {
        return backlog.append(command, key, value);
    }

    public void registerReplica(String replicaId, String address, long nowMillis) {
        replicas.put(replicaId, new ReplicaInfo(replicaId, address, 0L, nowMillis, true));
    }

    public void recordHeartbeat(String replicaId, long acknowledgedOffset, long nowMillis) {
        replicas.computeIfPresent(replicaId, (id, info) ->
                new ReplicaInfo(id, info.address(), acknowledgedOffset, nowMillis, true));
    }

    public void markStaleReplicasOffline(long nowMillis, long timeoutMillis) {
        replicas.replaceAll((id, info) -> {
            if (info.online() && (nowMillis - info.lastHeartbeatMillis()) > timeoutMillis) {
                return new ReplicaInfo(id, info.address(), info.acknowledgedOffset(), info.lastHeartbeatMillis(), false);
            }
            return info;
        });
    }

    /**
     * Attempts incremental catch-up for a replica; returns empty when a full sync is needed.
     *
     * @param replicaOffset replica's last applied offset
     * @return delta events or empty if full sync required
     */
    public Optional<List<ReplicationBacklog.ReplicationEvent>> syncFrom(long replicaOffset) {
        return backlog.readSince(replicaOffset);
    }

    public long getPrimaryOffset() {
        return backlog.getCurrentOffset();
    }

    public Collection<ReplicaInfo> getReplicas() {
        return Collections.unmodifiableCollection(replicas.values());
    }
}
