package io.jcachedb.core.db;

import io.jcachedb.core.exception.InvalidArgumentException;

/**
 * Configuration for an individual isolated JCacheDB database instance.
 *
 * @param name               unique validated database name (e.g. {@code agridoot})
 * @param maxMemoryBytes     estimated memory ceiling in bytes
 * @param evictionPolicyName eviction policy name ({@code LRU}, {@code LFU}, {@code RANDOM}, {@code VOLATILE_TTL}, {@code NO_EVICTION})
 * @param persistenceEnabled whether snapshots/AOF should persist this database to disk
 */
public record DatabaseConfiguration(
        String name,
        long maxMemoryBytes,
        String evictionPolicyName,
        boolean persistenceEnabled
) {
    /** Default memory cap per database: 512 MB. */
    public static final long DEFAULT_MAX_MEMORY_BYTES = 512L * 1024L * 1024L;
    public static final String DEFAULT_EVICTION_POLICY = "LRU";

    public DatabaseConfiguration {
        validateDatabaseName(name);
        if (maxMemoryBytes <= 0) {
            throw new InvalidArgumentException("maxMemoryBytes must be positive");
        }
        if (evictionPolicyName == null || evictionPolicyName.isBlank()) {
            throw new InvalidArgumentException("evictionPolicyName must not be null or blank");
        }
    }

    /**
     * Returns default configuration for a named database.
     *
     * @param name validated database name
     * @return default {@link DatabaseConfiguration}
     */
    public static DatabaseConfiguration defaults(String name) {
        return new DatabaseConfiguration(name, DEFAULT_MAX_MEMORY_BYTES, DEFAULT_EVICTION_POLICY, true);
    }

    /**
     * Strictly validates a database name to prevent directory traversal and unsafe path characters.
     *
     * @param name candidate database name
     */
    public static void validateDatabaseName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidArgumentException("Database name must not be null or blank");
        }
        if (!name.matches("[a-zA-Z0-9_-]{1,64}")) {
            throw new InvalidArgumentException(
                    "Invalid database name '" + name + "': only letters, digits, '_' and '-' allowed (max 64 chars)"
            );
        }
    }
}
