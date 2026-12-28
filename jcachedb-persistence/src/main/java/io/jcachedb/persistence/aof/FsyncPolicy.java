package io.jcachedb.persistence.aof;

/**
 * Controls how aggressively JCacheDB flushes AOF writes to stable storage.
 *
 * <ul>
 *   <li>{@link #ALWAYS} — fsync after every write (highest durability, lowest throughput).</li>
 *   <li>{@link #EVERY_SECOND} — fsync once per second (at most ~1s data loss on OS crash).</li>
 *   <li>{@link #NO} — rely on OS page cache flushing (highest throughput, least durability).</li>
 * </ul>
 */
public enum FsyncPolicy {
    ALWAYS,
    EVERY_SECOND,
    NO
}
