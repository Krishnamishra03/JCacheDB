package io.jcachedb.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;

/**
 * Coordinates server startup, JVM shutdown hook registration, and graceful teardown.
 */
public final class ServerLifecycleManager {

    private static final Logger log = LoggerFactory.getLogger(ServerLifecycleManager.class);

    private final TCPServer server;
    private final CountDownLatch shutdownLatch;

    /**
     * Wraps a {@link TCPServer} instance for managed lifecycle execution.
     *
     * @param server server to manage
     */
    public ServerLifecycleManager(TCPServer server) {
        this.server = server;
        this.shutdownLatch = new CountDownLatch(1);
    }

    /**
     * Starts the server and registers a JVM shutdown hook for graceful stop.
     *
     * @throws IOException if the server fails to bind
     */
    public void startWithShutdownHook() throws IOException {
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().name("jcachedb-shutdown").unstarted(() -> {
            log.info("Shutdown signal received.");
            server.stop();
            shutdownLatch.countDown();
        }));
        server.start();
    }

    /**
     * Blocks the calling thread until the shutdown hook finishes stopping the server.
     *
     * @throws InterruptedException if interrupted while awaiting shutdown
     */
    public void awaitShutdown() throws InterruptedException {
        shutdownLatch.await();
    }
}
