package io.jcachedb.server.tx;

import io.jcachedb.core.storage.CacheEntry;
import io.jcachedb.core.storage.StorageEngine;
import io.jcachedb.server.security.AuthManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-client Redis-style transaction state holding queued commands and WATCHed key versions.
 *
 * <p>Uses optimistic concurrency: {@link #watch} captures each key's current entry version
 * (or {@code -1} if absent). At {@code EXEC} time, if any watched key's version changed,
 * was deleted, or expired, the transaction aborts and returns {@code NIL}.
 */
public final class TransactionState {

    private static final long ABSENT_VERSION = -1L;

    private boolean inMulti = false;
    private String selectedDatabase = "default";
    private AuthManager.Role authenticatedRole = null;
    private final List<String> queuedCommands = new ArrayList<>();
    private final Map<String, Long> watchedVersions = new HashMap<>();

    public AuthManager.Role getAuthenticatedRole() {
        return authenticatedRole;
    }

    public void setAuthenticatedRole(AuthManager.Role authenticatedRole) {
        this.authenticatedRole = authenticatedRole;
    }

    public String getSelectedDatabase() {
        return selectedDatabase;
    }

    public void setSelectedDatabase(String selectedDatabase) {
        this.selectedDatabase = selectedDatabase;
    }

    public boolean isInMulti() {
        return inMulti;
    }

    public void begin() {
        this.inMulti = true;
        this.queuedCommands.clear();
    }

    public void queue(String rawCommand) {
        queuedCommands.add(rawCommand);
    }

    public List<String> drainQueue() {
        List<String> copy = List.copyOf(queuedCommands);
        queuedCommands.clear();
        inMulti = false;
        return copy;
    }

    public void discard() {
        queuedCommands.clear();
        watchedVersions.clear();
        inMulti = false;
    }

    public void watch(String key, StorageEngine engine) {
        long version = engine.getEntry(key).map(CacheEntry::getVersion).orElse(ABSENT_VERSION);
        watchedVersions.put(key, version);
    }

    public void unwatchAll() {
        watchedVersions.clear();
    }

    /**
     * Checks whether any watched key was modified, created, deleted, or expired
     * since {@code WATCH} was called.
     *
     * @param engine storage engine to verify current versions against
     * @return {@code true} if the transaction must abort due to a concurrent change
     */
    public boolean hasWatchedConflict(StorageEngine engine) {
        for (Map.Entry<String, Long> entry : watchedVersions.entrySet()) {
            long currentVersion = engine.getEntry(entry.getKey())
                    .map(CacheEntry::getVersion)
                    .orElse(ABSENT_VERSION);
            if (currentVersion != entry.getValue()) {
                return true;
            }
        }
        return false;
    }
}
