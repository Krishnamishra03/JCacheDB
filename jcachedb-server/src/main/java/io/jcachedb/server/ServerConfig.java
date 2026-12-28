package io.jcachedb.server;

import io.jcachedb.core.exception.InvalidArgumentException;

/**
 * Immutable configuration settings for the JCacheDB TCP server.
 *
 * @param host                bind address (defaults to {@code 127.0.0.1})
 * @param port                TCP listen port ({@code 0} lets the OS pick an ephemeral port)
 * @param maxConnections      maximum simultaneous client connections allowed
 * @param idleTimeoutMillis   per-connection read timeout in milliseconds
 * @param maxRequestBytes     maximum allowed byte length of a single incoming line request
 */
public record ServerConfig(
        String host,
        int port,
        int maxConnections,
        int idleTimeoutMillis,
        int maxRequestBytes
) {
    /** Default bind host (localhost only for security). */
    public static final String DEFAULT_HOST = "127.0.0.1";
    /** Default JCacheDB TCP port. */
    public static final int DEFAULT_PORT = 7379;
    /** Default maximum concurrent client connections. */
    public static final int DEFAULT_MAX_CONNECTIONS = 10_000;
    /** Default idle timeout: 300 seconds. */
    public static final int DEFAULT_IDLE_TIMEOUT_MILLIS = 300_000;
    /** Default maximum single request line size: 64 KB. */
    public static final int DEFAULT_MAX_REQUEST_BYTES = 64 * 1024;

    public ServerConfig {
        if (host == null || host.isBlank()) {
            throw new InvalidArgumentException("Server host must not be null or blank");
        }
        if (port < 0 || port > 65_535) {
            throw new InvalidArgumentException("Server port must be between 0 and 65535");
        }
        if (maxConnections <= 0) {
            throw new InvalidArgumentException("maxConnections must be positive");
        }
        if (idleTimeoutMillis < 0) {
            throw new InvalidArgumentException("idleTimeoutMillis must be non-negative");
        }
        if (maxRequestBytes <= 0) {
            throw new InvalidArgumentException("maxRequestBytes must be positive");
        }
    }

    /**
     * Returns the default production-safe localhost configuration.
     *
     * @return default {@link ServerConfig}
     */
    public static ServerConfig defaults() {
        return new ServerConfig(
                DEFAULT_HOST,
                DEFAULT_PORT,
                DEFAULT_MAX_CONNECTIONS,
                DEFAULT_IDLE_TIMEOUT_MILLIS,
                DEFAULT_MAX_REQUEST_BYTES
        );
    }
}
