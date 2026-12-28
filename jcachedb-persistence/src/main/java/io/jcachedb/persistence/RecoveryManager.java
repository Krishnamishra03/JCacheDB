package io.jcachedb.persistence;

import io.jcachedb.core.storage.CacheEntry;
import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.aof.AOFReader;
import io.jcachedb.persistence.aof.AOFRecord;
import io.jcachedb.persistence.snapshot.SnapshotReader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

/**
 * Coordinates crash recovery by loading the latest snapshot and replaying
 * only AOF records strictly newer than the snapshot's checkpoint sequence.
 */
public final class RecoveryManager {

    private final SnapshotReader snapshotReader = new SnapshotReader();
    private final AOFReader aofReader = new AOFReader();

    /**
     * Summary of a full database recovery pass.
     *
     * @param snapshotEntries  entries restored from snapshot
     * @param replayedRecords  AOF records replayed after the checkpoint
     * @param highestSequence  latest recovered sequence number
     * @param truncatedAofTail {@code true} if a torn trailing AOF record was skipped
     */
    public record RecoveryReport(
            int snapshotEntries,
            int replayedRecords,
            long highestSequence,
            boolean truncatedAofTail
    ) {
    }

    /**
     * Restores {@code engine} from {@code snapshotFile} followed by {@code aofFile}.
     *
     * @param snapshotFile snapshot path (may not exist)
     * @param aofFile      AOF path (may not exist)
     * @param engine       target storage engine
     * @param clock        time source used to skip expired keys
     * @return recovery report
     */
    public RecoveryReport recover(Path snapshotFile, Path aofFile, InMemoryStorageEngine engine, Clock clock) {
        SnapshotReader.LoadResult snap = snapshotReader.read(snapshotFile, engine, clock);
        AOFReader.ReadResult aof = aofReader.read(aofFile, snap.checkpointSequence());

        long now = clock.millis();
        int replayed = 0;
        for (AOFRecord record : aof.records()) {
            applyRecord(record, engine, now);
            replayed++;
        }
        return new RecoveryReport(
                snap.loadedEntries(),
                replayed,
                aof.highestSequence(),
                aof.truncatedTail()
        );
    }

    private static void applyRecord(AOFRecord record, InMemoryStorageEngine engine, long nowMillis) {
        List<byte[]> args = record.args();
        switch (record.command()) {
            case "SET" -> {
                if (args.size() >= 2) {
                    String key = new String(args.get(0), StandardCharsets.UTF_8);
                    engine.set(key, args.get(1));
                }
            }
            case "SETAT" -> {
                if (args.size() >= 3) {
                    String key = new String(args.get(0), StandardCharsets.UTF_8);
                    long expiresAt = Long.parseLong(new String(args.get(2), StandardCharsets.UTF_8));
                    if (expiresAt == CacheEntry.NO_EXPIRATION || expiresAt > nowMillis) {
                        engine.set(key, args.get(1), expiresAt);
                    } else {
                        engine.delete(key);
                    }
                }
            }
            case "DEL" -> {
                for (byte[] arg : args) {
                    engine.delete(new String(arg, StandardCharsets.UTF_8));
                }
            }
            case "FLUSHDB" -> engine.clear();
            default -> {
                // Ignore unsupported commands during baseline replay.
            }
        }
    }
}
