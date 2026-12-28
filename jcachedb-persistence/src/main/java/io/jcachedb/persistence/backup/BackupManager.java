package io.jcachedb.persistence.backup;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.PersistenceException;
import io.jcachedb.persistence.snapshot.SnapshotReader;
import io.jcachedb.persistence.snapshot.SnapshotWriter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Creates, verifies, and restores GZIP-compressed {@code .jdbbackup} archives
 * wrapping JCacheDB's CRC32-protected binary snapshot format.
 */
public final class BackupManager {

    private static final DateTimeFormatter FILE_TS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").withZone(ZoneOffset.UTC);

    private final SnapshotWriter snapshotWriter = new SnapshotWriter();
    private final SnapshotReader snapshotReader = new SnapshotReader();

    /**
     * Summary returned after creating a backup archive.
     *
     * @param backupFile path to the created {@code .jdbbackup} file
     * @param entryCount number of live keys backed up
     * @param sizeBytes  compressed archive size in bytes
     */
    public record BackupInfo(Path backupFile, int entryCount, long sizeBytes) {
    }

    /**
     * Creates a compressed {@code <dbName>_<timestamp>.jdbbackup} archive in {@code backupDir}.
     *
     * @param databaseName logical database name
     * @param engine       source storage engine
     * @param backupDir    destination directory for backup files
     * @param clock        time source
     * @return backup metadata
     */
    public BackupInfo createBackup(
            String databaseName,
            InMemoryStorageEngine engine,
            Path backupDir,
            Clock clock
    ) {
        try {
            Files.createDirectories(backupDir);
            String fileName = databaseName + "_" + FILE_TS.format(Instant.ofEpochMilli(clock.millis())) + ".jdbbackup";
            Path tempSnapshot = backupDir.resolve(fileName + ".snap.tmp");
            Path backupFile = backupDir.resolve(fileName);

            int count = snapshotWriter.write(engine, tempSnapshot, clock.millis(), engine.getCurrentVersion());
            try (InputStream in = Files.newInputStream(tempSnapshot);
                 OutputStream out = new GZIPOutputStream(Files.newOutputStream(backupFile))) {
                in.transferTo(out);
            } finally {
                Files.deleteIfExists(tempSnapshot);
            }
            return new BackupInfo(backupFile, count, Files.size(backupFile));
        } catch (IOException e) {
            throw new PersistenceException("Failed to create backup for database '" + databaseName + "'", e);
        }
    }

    /**
     * Restores a {@code .jdbbackup} archive into {@code targetEngine}, verifying
     * the inner snapshot's magic header, format version, and CRC32 checksum.
     *
     * @param backupFile   path to {@code .jdbbackup}
     * @param targetEngine destination storage engine
     * @param clock        time source
     * @return snapshot load result
     */
    public SnapshotReader.LoadResult restoreBackup(
            Path backupFile,
            InMemoryStorageEngine targetEngine,
            Clock clock
    ) {
        if (!Files.exists(backupFile)) {
            throw new PersistenceException("Backup file does not exist: " + backupFile);
        }
        Path tempSnapshot = null;
        try {
            tempSnapshot = Files.createTempFile("jcachedb-restore-", ".jdb");
            try (InputStream in = new GZIPInputStream(Files.newInputStream(backupFile));
                 OutputStream out = Files.newOutputStream(tempSnapshot)) {
                in.transferTo(out);
            }
            return snapshotReader.read(tempSnapshot, targetEngine, clock);
        } catch (IOException e) {
            throw new PersistenceException("Failed to restore backup from " + backupFile, e);
        } finally {
            if (tempSnapshot != null) {
                try {
                    Files.deleteIfExists(tempSnapshot);
                } catch (IOException ignored) {
                    // Best-effort cleanup of temp file.
                }
            }
        }
    }

    /**
     * Verifies a backup archive without mutating any live database.
     *
     * @param backupFile path to {@code .jdbbackup}
     * @param clock      time source
     * @return {@code true} if decompression and CRC32 validation both succeed
     */
    public boolean verifyBackup(Path backupFile, Clock clock) {
        try {
            restoreBackup(backupFile, new InMemoryStorageEngine(clock), clock);
            return true;
        } catch (PersistenceException e) {
            return false;
        }
    }
}
