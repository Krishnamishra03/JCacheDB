package io.jcachedb.server;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.core.storage.StorageEngine;

/**
 * Standalone entry point for the JCacheDB TCP Server.
 */
public final class ServerMain {

    private ServerMain() {
    }

    /**
     * Starts JCacheDB TCP server on {@code 127.0.0.1:7379} (or optional {@code host port} args).
     *
     * @param args optional {@code [host] [port]} arguments
     * @throws Exception if startup fails
     */
    public static void main(String[] args) throws Exception {
        String host = args.length >= 1 ? args[0] : ServerConfig.DEFAULT_HOST;
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : ServerConfig.DEFAULT_PORT;

        ServerConfig config = new ServerConfig(
                host,
                port,
                ServerConfig.DEFAULT_MAX_CONNECTIONS,
                ServerConfig.DEFAULT_IDLE_TIMEOUT_MILLIS,
                ServerConfig.DEFAULT_MAX_REQUEST_BYTES
        );
        StorageEngine engine = new InMemoryStorageEngine();
        TCPServer server = new TCPServer(config, engine);

        ServerLifecycleManager lifecycle = new ServerLifecycleManager(server);
        lifecycle.startWithShutdownHook();
        lifecycle.awaitShutdown();
    }
}
