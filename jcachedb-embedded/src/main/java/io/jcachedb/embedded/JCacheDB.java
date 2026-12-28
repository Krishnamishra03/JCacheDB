package io.jcachedb.embedded;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.persistence.PersistenceException;
import io.jcachedb.persistence.snapshot.SnapshotManager;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Offline-first embedded JCacheDB database (no TCP server required).
 *
 * <p>Usage:
 * <pre>{@code
 * try (JCacheDB db = JCacheDB.open("./mydatabase")) {
 *     db.set("name", "Krishna");
 *     String name = db.get("name");
 *     db.delete("city");
 * }
 * }</pre>
 *
 * <p>Acquires an exclusive OS file lock on {@code database.lock} to prevent unsafe
 * concurrent access across processes or duplicate opens inside the same JVM.
 */
public final class JCacheDB implements AutoCloseable {

    private static final String LOCK_FILE = "database.lock";
    private static final String SNAPSHOT_FILE = "snapshot.jdb";

    private final InMemoryStorageEngine engine;
    private final Path directory;
    private final SnapshotManager snapshotManager;
    private final FileChannel lockChannel;
    private final FileLock fileLock;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private JCacheDB(
            InMemoryStorageEngine engine,
            Path directory,
            SnapshotManager snapshotManager,
            FileChannel lockChannel,
            FileLock fileLock
    ) {
        this.engine = engine;
        this.directory = directory;
        this.snapshotManager = snapshotManager;
        this.lockChannel = lockChannel;
        this.fileLock = fileLock;
    }

    /**
     * Opens or creates a persistent embedded database at {@code directoryPath}.
     *
     * @param directoryPath path to the local database folder
     * @return open {@link JCacheDB} instance
     */
    public static JCacheDB open(String directoryPath) {
        return open(Path.of(directoryPath), Clock.systemUTC());
    }

    /**
     * Opens or creates a persistent embedded database using an injectable {@link Clock}.
     *
     * @param directory database directory
     * @param clock     time source
     * @return open {@link JCacheDB} instance
     */
    public static JCacheDB open(Path directory, Clock clock) {
        try {
            Files.createDirectories(directory);
            Path lockPath = directory.resolve(LOCK_FILE);
            FileChannel channel = FileChannel.open(
                    lockPath,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE
            );
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException e) {
                channel.close();
                throw new PersistenceException("Database is already locked by another handle: " + directory, e);
            }
            if (lock == null) {
                channel.close();
                throw new PersistenceException("Database is already locked by another process: " + directory);
            }

            InMemoryStorageEngine engine = new InMemoryStorageEngine(clock);
            SnapshotManager snapshots = new SnapshotManager(directory.resolve(SNAPSHOT_FILE), engine, clock);
            snapshots.load();
            return new JCacheDB(engine, directory, snapshots, channel, lock);
        } catch (IOException e) {
            throw new PersistenceException("Failed to open embedded database at " + directory, e);
        }
    }

    /**
     * Creates an in-memory-only embedded database with zero disk persistence.
     *
     * @return open in-memory {@link JCacheDB} instance
     */
    public static JCacheDB inMemory() {
        return inMemory(Clock.systemUTC());
    }

    /**
     * Creates an in-memory-only embedded database with an injectable {@link Clock}.
     *
     * @param clock time source
     * @return open in-memory {@link JCacheDB} instance
     */
    public static JCacheDB inMemory(Clock clock) {
        return new JCacheDB(new InMemoryStorageEngine(clock), null, null, null, null);
    }

    public void set(String key, String value) {
        ensureOpen();
        engine.set(key, value);
    }

    public void set(String key, byte[] value) {
        ensureOpen();
        engine.set(key, value);
    }

    public void setEx(String key, long seconds, String value) {
        ensureOpen();
        engine.setWithOptions(key, value.getBytes(StandardCharsets.UTF_8), seconds * 1_000L, false, false, false);
    }

    public String get(String key) {
        ensureOpen();
        return engine.getString(key).orElse(null);
    }

    public boolean exists(String key) {
        ensureOpen();
        return engine.exists(key);
    }

    public boolean delete(String key) {
        ensureOpen();
        return engine.delete(key);
    }

    public long increment(String key) {
        ensureOpen();
        return engine.incrementBy(key, 1L);
    }

    public int size() {
        ensureOpen();
        return engine.size();
    }

    public void clear() {
        ensureOpen();
        engine.clear();
    }

    /**
     * Flushes a consistent CRC32-verified snapshot to disk (no-op in memory-only mode).
     *
     * @return number of live keys persisted
     */
    public int flush() {
        ensureOpen();
        if (snapshotManager == null) {
            return 0;
        }
        return snapshotManager.save(engine.getCurrentVersion());
    }

    public Path getDirectory() {
        return directory;
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("JCacheDB instance is already closed");
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            if (snapshotManager != null) {
                snapshotManager.save(engine.getCurrentVersion());
            }
        } finally {
            try {
                if (fileLock != null && fileLock.isValid()) {
                    fileLock.release();
                }
            } catch (IOException ignored) {
                // Ignore lock release failure on shutdown.
            }
            try {
                if (lockChannel != null && lockChannel.isOpen()) {
                    lockChannel.close();
                }
            } catch (IOException ignored) {
                // Ignore channel close failure on shutdown.
            }
        }
    }
}
