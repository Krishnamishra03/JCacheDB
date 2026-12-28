package io.jcachedb.persistence.snapshot;

import io.jcachedb.core.storage.CacheEntry;
import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.PersistenceException;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Arrays;
import java.util.zip.CRC32;

/**
 * Reads and verifies versioned binary JCacheDB snapshot files using CRC32 validation.
 * Never uses unsafe Java native object deserialization.
 */
public final class SnapshotReader {

    /**
     * Metadata returned after successfully loading a snapshot.
     *
     * @param createdAtMillis    snapshot creation timestamp
     * @param checkpointSequence AOF sequence checkpoint recorded in the snapshot
     * @param loadedEntries      number of live (non-expired) entries restored
     * @param skippedExpired     number of expired entries skipped during restore
     */
    public record LoadResult(
            long createdAtMillis,
            long checkpointSequence,
            int loadedEntries,
            int skippedExpired
    ) {
    }

    /**
     * Validates and loads a snapshot file into {@code engine}.
     *
     * @param file   snapshot file path
     * @param engine target storage engine
     * @param clock  clock used to skip already-expired entries
     * @return load summary including the checkpoint sequence
     */
    public LoadResult read(Path file, InMemoryStorageEngine engine, Clock clock) {
        if (!Files.exists(file)) {
            return new LoadResult(0L, 0L, 0, 0);
        }
        try {
            byte[] allBytes = Files.readAllBytes(file);
            if (allBytes.length < 4 + 4 + 8 + 8 + 4 + 8) {
                throw new PersistenceException("Snapshot file is truncated or too small: " + file);
            }

            int payloadLength = allBytes.length - Long.BYTES;
            CRC32 crc = new CRC32();
            crc.update(allBytes, 0, payloadLength);
            long computedChecksum = crc.getValue();

            DataInputStream checksumIn = new DataInputStream(new ByteArrayInputStream(allBytes, payloadLength, Long.BYTES));
            long storedChecksum = checksumIn.readLong();
            if (computedChecksum != storedChecksum) {
                throw new PersistenceException("Snapshot CRC32 mismatch (file may be corrupted): " + file);
            }

            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(allBytes, 0, payloadLength));
            byte[] magic = new byte[SnapshotWriter.MAGIC.length];
            dis.readFully(magic);
            if (!Arrays.equals(magic, SnapshotWriter.MAGIC)) {
                throw new PersistenceException("Invalid snapshot magic header in " + file);
            }
            int version = dis.readInt();
            if (version != SnapshotWriter.FORMAT_VERSION) {
                throw new PersistenceException("Unsupported snapshot version: " + version);
            }

            long createdAtMillis = dis.readLong();
            long checkpointSequence = dis.readLong();
            int entryCount = dis.readInt();
            if (entryCount < 0) {
                throw new PersistenceException("Negative entry count in snapshot: " + entryCount);
            }

            long now = clock.millis();
            int loaded = 0;
            int skippedExpired = 0;

            for (int i = 0; i < entryCount; i++) {
                int keyLen = dis.readInt();
                if (keyLen < 0 || keyLen > dis.available()) {
                    throw new PersistenceException("Invalid key length in snapshot: " + keyLen);
                }
                byte[] keyBytes = new byte[keyLen];
                dis.readFully(keyBytes);
                String key = new String(keyBytes, StandardCharsets.UTF_8);

                int valLen = dis.readInt();
                if (valLen < 0 || valLen > dis.available()) {
                    throw new PersistenceException("Invalid value length in snapshot: " + valLen);
                }
                byte[] valBytes = new byte[valLen];
                dis.readFully(valBytes);
                long expiresAtMillis = dis.readLong();

                if (expiresAtMillis != CacheEntry.NO_EXPIRATION && expiresAtMillis <= now) {
                    skippedExpired++;
                    continue;
                }
                engine.set(key, valBytes, expiresAtMillis);
                loaded++;
            }

            return new LoadResult(createdAtMillis, checkpointSequence, loaded, skippedExpired);
        } catch (IOException e) {
            throw new PersistenceException("Failed to read snapshot from " + file, e);
        }
    }
}
