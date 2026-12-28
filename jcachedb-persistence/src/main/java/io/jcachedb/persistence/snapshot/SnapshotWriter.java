package io.jcachedb.persistence.snapshot;

import io.jcachedb.core.storage.CacheEntry;
import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.PersistenceException;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;

/**
 * Writes consistent point-in-time JCacheDB snapshots in a versioned binary format
 * protected by a trailing CRC32 checksum and atomic temporary-file replacement.
 *
 * <p>Binary format (v1):
 * <pre>
 * [4 bytes] magic "JCDB"
 * [4 bytes] formatVersion (1)
 * [8 bytes] createdAtMillis
 * [8 bytes] checkpointSequence
 * [4 bytes] entryCount
 * Repeated entryCount times:
 *   [4 bytes] keyLength
 *   [N bytes] keyUtf8
 *   [4 bytes] valueLength
 *   [M bytes] valueBytes
 *   [8 bytes] expiresAtMillis (-1 if persistent)
 * [8 bytes] crc32Checksum (over all preceding bytes)
 * </pre>
 */
public final class SnapshotWriter {

    public static final byte[] MAGIC = new byte[]{'J', 'C', 'D', 'B'};
    public static final int FORMAT_VERSION = 1;

    /**
     * Writes a snapshot of {@code engine} to {@code targetFile} atomically via a temp file.
     *
     * @param engine             storage engine to snapshot
     * @param targetFile         destination snapshot path
     * @param createdAtMillis    snapshot timestamp in epoch milliseconds
     * @param checkpointSequence monotonic AOF sequence covered by this snapshot
     * @return number of entries written
     */
    public int write(InMemoryStorageEngine engine, Path targetFile, long createdAtMillis, long checkpointSequence) {
        Map<String, CacheEntry> entries = engine.snapshotLiveEntries();
        Path parent = targetFile.toAbsolutePath().getParent();
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempFile = targetFile.resolveSibling(targetFile.getFileName() + ".tmp");

            CRC32 crc = new CRC32();
            try (FileOutputStream fos = new FileOutputStream(tempFile.toFile());
                 CheckedOutputStream cos = new CheckedOutputStream(new BufferedOutputStream(fos, 8192), crc);
                 DataOutputStream dos = new DataOutputStream(cos)) {

                dos.write(MAGIC);
                dos.writeInt(FORMAT_VERSION);
                dos.writeLong(createdAtMillis);
                dos.writeLong(checkpointSequence);
                dos.writeInt(entries.size());

                for (Map.Entry<String, CacheEntry> e : entries.entrySet()) {
                    byte[] keyBytes = e.getKey().getBytes(StandardCharsets.UTF_8);
                    byte[] valBytes = e.getValue().getValue();
                    dos.writeInt(keyBytes.length);
                    dos.write(keyBytes);
                    dos.writeInt(valBytes.length);
                    dos.write(valBytes);
                    dos.writeLong(e.getValue().getExpiresAtMillis());
                }
                dos.flush();

                long checksum = crc.getValue();
                // Write trailing checksum un-checked directly to the underlying FileOutputStream.
                DataOutputStream trailer = new DataOutputStream(fos);
                trailer.writeLong(checksum);
                trailer.flush();
                fos.getChannel().force(true);
            }

            try {
                Files.move(tempFile, targetFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
            return entries.size();
        } catch (IOException e) {
            throw new PersistenceException("Failed to write snapshot to " + targetFile, e);
        }
    }
}
