package io.jcachedb.core.db;

import io.jcachedb.core.exception.InvalidArgumentException;
import io.jcachedb.core.storage.CollectionStore;
import io.jcachedb.core.storage.InMemoryStorageEngine;

import java.time.Clock;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manages multiple isolated JCacheDB databases on a single host.
 * Each database owns its own {@link InMemoryStorageEngine} and {@link CollectionStore}
 * namespace so keys in one database never collide with or leak into another.
 */
public final class DatabaseManager {

    /** Isolated runtime container for one named database. */
    public static final class ManagedDatabase {
        private final AtomicReference<DatabaseConfiguration> config;
        private final InMemoryStorageEngine storageEngine;
        private final CollectionStore collectionStore;
        private final long createdAtMillis;
        private final AtomicLong lastModifiedAtMillis;

        ManagedDatabase(DatabaseConfiguration config, Clock clock) {
            this.config = new AtomicReference<>(config);
            this.storageEngine = new InMemoryStorageEngine(clock);
            this.collectionStore = new CollectionStore();
            long now = clock.millis();
            this.createdAtMillis = now;
            this.lastModifiedAtMillis = new AtomicLong(now);
        }

        public DatabaseConfiguration getConfiguration() {
            return config.get();
        }

        public InMemoryStorageEngine getStorageEngine() {
            return storageEngine;
        }

        public CollectionStore getCollectionStore() {
            return collectionStore;
        }

        public long getCreatedAtMillis() {
            return createdAtMillis;
        }

        public long getLastModifiedAtMillis() {
            return lastModifiedAtMillis.get();
        }

        public void touch(long nowMillis) {
            lastModifiedAtMillis.accumulateAndGet(nowMillis, Math::max);
        }
    }

    public static final String DEFAULT_DATABASE = "default";

    private final Clock clock;
    private final ConcurrentHashMap<String, ManagedDatabase> databases = new ConcurrentHashMap<>();
    private final ReentrantLock adminLock = new ReentrantLock();

    public DatabaseManager() {
        this(Clock.systemUTC());
    }

    public DatabaseManager(Clock clock) {
        this.clock = clock;
        createDatabase(DatabaseConfiguration.defaults(DEFAULT_DATABASE));
    }

    public ManagedDatabase createDatabase(String name) {
        return createDatabase(DatabaseConfiguration.defaults(name));
    }

    public ManagedDatabase createDatabase(DatabaseConfiguration config) {
        String key = normalize(config.name());
        adminLock.lock();
        try {
            if (databases.containsKey(key)) {
                throw new InvalidArgumentException("Database already exists: " + config.name());
            }
            ManagedDatabase db = new ManagedDatabase(config, clock);
            databases.put(key, db);
            return db;
        } finally {
            adminLock.unlock();
        }
    }

    public Optional<ManagedDatabase> getDatabase(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(databases.get(normalize(name)));
    }

    public ManagedDatabase openOrThrow(String name) {
        return getDatabase(name).orElseThrow(() ->
                new InvalidArgumentException("Database does not exist: " + name));
    }

    public void renameDatabase(String oldName, String newName) {
        DatabaseConfiguration.validateDatabaseName(newName);
        String oldKey = normalize(oldName);
        String newKey = normalize(newName);
        adminLock.lock();
        try {
            ManagedDatabase db = databases.get(oldKey);
            if (db == null) {
                throw new InvalidArgumentException("Database does not exist: " + oldName);
            }
            if (databases.containsKey(newKey)) {
                throw new InvalidArgumentException("Database already exists: " + newName);
            }
            databases.remove(oldKey);
            DatabaseConfiguration oldCfg = db.getConfiguration();
            db.config.set(new DatabaseConfiguration(
                    newName, oldCfg.maxMemoryBytes(), oldCfg.evictionPolicyName(), oldCfg.persistenceEnabled()));
            db.touch(clock.millis());
            databases.put(newKey, db);
        } finally {
            adminLock.unlock();
        }
    }

    public boolean dropDatabase(String name) {
        String key = normalize(name);
        adminLock.lock();
        try {
            if (DEFAULT_DATABASE.equals(key)) {
                throw new InvalidArgumentException("Cannot drop the default database");
            }
            ManagedDatabase removed = databases.remove(key);
            if (removed == null) {
                return false;
            }
            removed.getStorageEngine().clear();
            removed.getCollectionStore().clear();
            return true;
        } finally {
            adminLock.unlock();
        }
    }

    public Collection<String> listDatabaseNames() {
        return Collections.unmodifiableList(
                databases.values().stream()
                        .map(db -> db.getConfiguration().name())
                        .sorted()
                        .toList()
        );
    }

    public int getDatabaseCount() {
        return databases.size();
    }

    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
