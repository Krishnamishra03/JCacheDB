package io.jcachedb.core.storage;

/**
 * Supported value data types stored by JCacheDB.
 *
 * <p>Phase 1 implements {@link #STRING} (binary-safe byte arrays).
 * Additional collection types will be enabled in Phase 8.
 */
public enum DataType {
    STRING,
    LIST,
    SET,
    HASH,
    ZSET
}
