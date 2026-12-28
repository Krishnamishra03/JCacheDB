package io.jcachedb.persistence;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.aof.AOFReader;
import io.jcachedb.persistence.aof.AOFRewriter;
import io.jcachedb.persistence.aof.AOFWriter;
import io.jcachedb.persistence.aof.FsyncPolicy;
import io.jcachedb.persistence.snapshot.SnapshotManager;
import io.jcachedb.persistence.snapshot.SnapshotReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PersistenceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldSaveAndRestoreSnapshotWithBinaryDataAndExpiration() {
        Clock clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC);
        InMemoryStorageEngine source = new InMemoryStorageEngine(clock);
        source.set("name", "Krishna");
        source.set("bin", new byte[]{0x00, 0x7F, (byte) 0xFF});
        source.set("live_ttl", "yes".getBytes(StandardCharsets.UTF_8), 1_060_000L);
        source.set("expired_ttl", "no".getBytes(StandardCharsets.UTF_8), 999_000L);

        Path snapshot = tempDir.resolve("dump.jcdb");
        SnapshotManager manager = new SnapshotManager(snapshot, source, clock);
        assertThat(manager.save(10L)).isEqualTo(3);

        InMemoryStorageEngine restored = new InMemoryStorageEngine(clock);
        SnapshotReader.LoadResult result = new SnapshotReader().read(snapshot, restored, clock);

        assertThat(result.checkpointSequence()).isEqualTo(10L);
        assertThat(result.loadedEntries()).isEqualTo(3);
        assertThat(restored.getString("name")).contains("Krishna");
        assertThat(restored.get("bin").orElseThrow()).containsExactly(0x00, 0x7F, (byte) 0xFF);
        assertThat(restored.ttlMillis("live_ttl")).isEqualTo(60_000L);
        assertThat(restored.exists("expired_ttl")).isFalse();
    }

    @Test
    void shouldDetectCorruptedAndTruncatedSnapshots() throws IOException {
        Clock clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC);
        InMemoryStorageEngine source = new InMemoryStorageEngine(clock);
        source.set("k", "value");

        Path snapshot = tempDir.resolve("corrupt.jcdb");
        new SnapshotManager(snapshot, source, clock).save(1L);

        byte[] data = Files.readAllBytes(snapshot);
        data[10] ^= 0x55; // flip a payload byte
        Files.write(snapshot, data);

        assertThatThrownBy(() -> new SnapshotReader().read(snapshot, new InMemoryStorageEngine(clock), clock))
                .isInstanceOf(PersistenceException.class)
                .hasMessageContaining("CRC32");

        Path truncated = tempDir.resolve("tiny.jcdb");
        Files.write(truncated, new byte[]{'J', 'C', 'D', 'B'});
        assertThatThrownBy(() -> new SnapshotReader().read(truncated, new InMemoryStorageEngine(clock), clock))
                .isInstanceOf(PersistenceException.class)
                .hasMessageContaining("truncated");
    }

    @Test
    void shouldRecoverFromSnapshotAndAofWithoutReplayingCheckpointTwice() throws IOException {
        Clock clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC);
        Path snapshot = tempDir.resolve("snap.jcdb");
        Path aof = tempDir.resolve("appendonly.aof");

        // Initial state saved at checkpoint seq=2
        InMemoryStorageEngine original = new InMemoryStorageEngine(clock);
        original.set("a", "snapA");
        new SnapshotManager(snapshot, original, clock).save(2L);

        // Append records 1..4 (1 and 2 must be skipped during recovery!)
        try (AOFWriter writer = new AOFWriter(aof, FsyncPolicy.ALWAYS, 0L)) {
            writer.append("SET", List.of(bytes("a"), bytes("oldPreSnap"))); // seq 1 (skip)
            writer.append("DEL", List.of(bytes("a")));                        // seq 2 (skip)
            writer.append("SET", List.of(bytes("b"), bytes("postSnapB")));    // seq 3 (apply)
            writer.append("SET", List.of(bytes("c"), bytes("postSnapC")));    // seq 4 (apply)
        }

        // Simulate crash leaving a partial/torn trailing record
        Files.write(aof, new byte[]{0x00, 0x00, 0x00, 0x20, 0x01, 0x02}, StandardOpenOption.APPEND);

        InMemoryStorageEngine recovered = new InMemoryStorageEngine(clock);
        RecoveryManager.RecoveryReport report = new RecoveryManager().recover(snapshot, aof, recovered, clock);

        assertThat(report.snapshotEntries()).isEqualTo(1);
        assertThat(report.replayedRecords()).isEqualTo(2);
        assertThat(report.truncatedAofTail()).isTrue();
        assertThat(report.highestSequence()).isEqualTo(4L);
        assertThat(recovered.getString("a")).contains("snapA");
        assertThat(recovered.getString("b")).contains("postSnapB");
        assertThat(recovered.getString("c")).contains("postSnapC");
    }

    @Test
    void shouldCompactAofUsingRewriter() {
        Clock clock = Clock.fixed(Instant.ofEpochMilli(2_000_000L), ZoneOffset.UTC);
        Path aof = tempDir.resolve("compact.aof");
        InMemoryStorageEngine engine = new InMemoryStorageEngine(clock);

        try (AOFWriter writer = new AOFWriter(aof, FsyncPolicy.EVERY_SECOND, 0L)) {
            for (int i = 0; i < 100; i++) {
                String v = "v" + i;
                engine.set("hot", v);
                writer.append("SET", List.of(bytes("hot"), bytes(v)));
            }
        }
        long sizeBefore = aof.toFile().length();
        int rewritten = new AOFRewriter().rewrite(engine, aof, 100L);
        long sizeAfter = aof.toFile().length();

        assertThat(rewritten).isEqualTo(1);
        assertThat(sizeAfter).isLessThan(sizeBefore);

        AOFReader.ReadResult read = new AOFReader().read(aof, 100L);
        assertThat(read.records()).hasSize(1);
        assertThat(read.records().getFirst().command()).isEqualTo("SETAT");
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
