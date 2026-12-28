package io.jcachedb.persistence.snapshot;

import io.jcachedb.core.storage.InMemoryStorageEngine;

import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Coordinates manual and background snapshot saves along with startup loads.
 */
public final class SnapshotManager {

    private final Path snapshotFile;
    private final InMemoryStorageEngine engine;
    private final Clock clock;
    private final SnapshotWriter writer = new SnapshotWriter();
    private final SnapshotReader reader = new SnapshotReader();
    private final AtomicLong lastSaveTimeMillis = new AtomicLong(0L);
    private final AtomicLong lastSaveDurationMillis = new AtomicLong(0L);

    public SnapshotManager(Path snapshotFile, InMemoryStorageEngine engine, Clock clock) {
        this.snapshotFile = snapshotFile;
        this.engine = engine;
        this.clock = clock;
    }

    public int save(long checkpointSequence) {
        long start = System.currentTimeMillis();
        int count = writer.write(engine, snapshotFile, clock.millis(), checkpointSequence);
        lastSaveTimeMillis.set(clock.millis());
        lastSaveDurationMillis.set(System.currentTimeMillis() - start);
        return count;
    }

    public CompletableFuture<Integer> saveInBackground(long checkpointSequence) {
        return CompletableFuture.supplyAsync(() -> save(checkpointSequence));
    }

    public SnapshotReader.LoadResult load() {
        return reader.read(snapshotFile, engine, clock);
    }

    public long getLastSaveTimeMillis() {
        return lastSaveTimeMillis.get();
    }

    public long getLastSaveDurationMillis() {
        return lastSaveDurationMillis.get();
    }

    public Path getSnapshotFile() {
        return snapshotFile;
    }
}
