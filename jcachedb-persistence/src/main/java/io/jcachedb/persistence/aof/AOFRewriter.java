package io.jcachedb.persistence.aof;

import io.jcachedb.core.storage.CacheEntry;
import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.PersistenceException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/**
 * Compacts an AOF file by writing only the current live key-value state
 * to a temporary file and atomically replacing the old log.
 */
public final class AOFRewriter {

    /**
     * Rewrites {@code targetAof} with minimal live {@code SETAT} records.
     *
     * @param engine        current storage engine state
     * @param targetAof     destination AOF file to replace
     * @param baseSequence  sequence number assigned to rewritten baseline records
     * @return number of live entries written during compaction
     */
    public int rewrite(InMemoryStorageEngine engine, Path targetAof, long baseSequence) {
        Map<String, CacheEntry> live = engine.snapshotLiveEntries();
        Path parent = targetAof.toAbsolutePath().getParent();
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempFile = targetAof.resolveSibling(targetAof.getFileName() + ".rewrite.tmp");
            Files.deleteIfExists(tempFile);

            try (AOFWriter writer = new AOFWriter(tempFile, FsyncPolicy.ALWAYS, baseSequence)) {
                for (Map.Entry<String, CacheEntry> e : live.entrySet()) {
                    writer.append("SETAT", List.of(
                            e.getKey().getBytes(StandardCharsets.UTF_8),
                            e.getValue().getValue(),
                            Long.toString(e.getValue().getExpiresAtMillis()).getBytes(StandardCharsets.UTF_8)
                    ));
                }
            }

            try {
                Files.move(tempFile, targetAof, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, targetAof, StandardCopyOption.REPLACE_EXISTING);
            }
            return live.size();
        } catch (IOException e) {
            throw new PersistenceException("Failed to rewrite AOF file: " + targetAof, e);
        }
    }
}
