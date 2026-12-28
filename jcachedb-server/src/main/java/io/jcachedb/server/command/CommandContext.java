package io.jcachedb.server.command;

import io.jcachedb.core.storage.CollectionStore;
import io.jcachedb.core.storage.StorageEngine;

import java.time.Clock;

/**
 * Execution context passed to every {@link Command}.
 */
public final class CommandContext {

    private final StorageEngine storageEngine;
    private final CollectionStore collectionStore;
    private final Clock clock;
    private final long serverStartedAtMillis;

    /**
     * Creates a command context backed by the given storage engine and system UTC clock.
     *
     * @param storageEngine backing storage engine
     */
    public CommandContext(StorageEngine storageEngine) {
        this(storageEngine, Clock.systemUTC());
    }

    /**
     * Creates a command context with an injectable clock.
     *
     * @param storageEngine backing storage engine
     * @param clock         time source
     */
    public CommandContext(StorageEngine storageEngine, Clock clock) {
        this.storageEngine = storageEngine;
        this.collectionStore = new CollectionStore();
        this.clock = clock;
        this.serverStartedAtMillis = clock.millis();
    }

    public StorageEngine getStorageEngine() {
        return storageEngine;
    }

    public CollectionStore getCollectionStore() {
        return collectionStore;
    }

    public Clock getClock() {
        return clock;
    }

    public long getServerStartedAtMillis() {
        return serverStartedAtMillis;
    }

    public long getUptimeSeconds() {
        return Math.max(0L, (clock.millis() - serverStartedAtMillis) / 1_000L);
    }
}
