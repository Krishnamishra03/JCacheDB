package io.jcachedb.persistence.backup;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.snapshot.SnapshotReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class BackupManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldCreateVerifyAndRestoreCompressedBackupAndRejectCorruption() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-28T10:30:00Z"), ZoneOffset.UTC);
        InMemoryStorageEngine source = new InMemoryStorageEngine(clock);
        source.set("name", "Krishna");
        source.set("city", "Indore");
        source.set("blob", "A".repeat(2_000));

        BackupManager backups = new BackupManager();
        BackupManager.BackupInfo info = backups.createBackup("agridoot", source, tempDir, clock);

        assertThat(info.backupFile().getFileName().toString())
                .isEqualTo("agridoot_2026-12-28_10-30-00.jdbbackup");
        assertThat(info.entryCount()).isEqualTo(3);
        assertThat(info.sizeBytes()).isLessThan(1_000L); // GZIP compresses repeated blob
        assertThat(backups.verifyBackup(info.backupFile(), clock)).isTrue();

        InMemoryStorageEngine restored = new InMemoryStorageEngine(clock);
        SnapshotReader.LoadResult load = backups.restoreBackup(info.backupFile(), restored, clock);
        assertThat(load.loadedEntries()).isEqualTo(3);
        assertThat(restored.getString("name")).contains("Krishna");
        assertThat(restored.getString("city")).contains("Indore");

        // Corrupt backup must fail verification
        Files.write(info.backupFile(), new byte[]{1, 2, 3, 4});
        assertThat(backups.verifyBackup(info.backupFile(), clock)).isFalse();
    }
}
