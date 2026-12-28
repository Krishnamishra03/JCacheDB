package io.jcachedb.server;

import io.jcachedb.core.storage.StorageEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Standalone TCP server using Java 21 virtual threads (one virtual thread per client).
 *
 * <p>Supports connection limits, per-client idle timeouts, bounded request buffers,
 * and graceful shutdown.
 */
public final class TCPServer implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(TCPServer.class);
    private static final int ACCEPT_BACKLOG = 1_024;
    private static final byte[] MAX_CONN_ERROR =
            "-ERR max number of clients reached\r\n".getBytes(StandardCharsets.UTF_8);

    private final ServerConfig config;
    private final ConnectionManager connectionManager;
    private final RequestDispatcher dispatcher;
    private final AtomicBoolean running;

    private ServerSocket serverSocket;
    private ExecutorService clientExecutor;
    private Thread acceptThread;

    /**
     * Creates a new TCP server instance.
     *
     * @param config        server network and limit configuration
     * @param storageEngine backing storage engine
     */
    public TCPServer(ServerConfig config, StorageEngine storageEngine) {
        this.config = config;
        this.connectionManager = new ConnectionManager(config.maxConnections());
        this.dispatcher = new RequestDispatcher(storageEngine);
        this.running = new AtomicBoolean(false);
    }

    /**
     * Binds the server socket and begins accepting client connections asynchronously.
     *
     * @throws IOException if binding the configured host and port fails
     */
    public synchronized void start() throws IOException {
        if (running.get()) {
            return;
        }
        InetAddress bindAddr = InetAddress.getByName(config.host());
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(bindAddr, config.port()), ACCEPT_BACKLOG);

        clientExecutor = Executors.newVirtualThreadPerTaskExecutor();
        running.set(true);

        acceptThread = Thread.ofVirtual()
                .name("jcachedb-accept-" + serverSocket.getLocalPort())
                .start(this::acceptLoop);

        log.info("JCacheDB TCP Server listening on {}:{} (maxConnections={}, idleTimeoutMs={})",
                config.host(), serverSocket.getLocalPort(), config.maxConnections(), config.idleTimeoutMillis());
    }

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket clientSocket = serverSocket.accept();
                clientSocket.setTcpNoDelay(true);
                if (config.idleTimeoutMillis() > 0) {
                    clientSocket.setSoTimeout(config.idleTimeoutMillis());
                }

                Optional<ClientSession> sessionOpt =
                        connectionManager.tryRegister(clientSocket, System.currentTimeMillis());

                if (sessionOpt.isEmpty()) {
                    rejectClientLimitReached(clientSocket);
                    continue;
                }

                ClientHandler handler = new ClientHandler(
                        sessionOpt.get(),
                        connectionManager,
                        dispatcher,
                        config.maxRequestBytes()
                );
                clientExecutor.submit(handler);
            } catch (SocketException e) {
                if (!running.get()) {
                    break;
                }
                log.warn("Accept socket error: {}", e.getMessage());
            } catch (IOException e) {
                if (!running.get()) {
                    break;
                }
                log.error("Failed to accept client connection", e);
            }
        }
    }

    private void rejectClientLimitReached(Socket socket) {
        log.warn("Rejecting client {} — maxConnections ({}) reached",
                socket.getRemoteSocketAddress(), config.maxConnections());
        try (socket; OutputStream out = socket.getOutputStream()) {
            out.write(MAX_CONN_ERROR);
            out.flush();
        } catch (IOException ignored) {
            // Best-effort rejection notice.
        }
    }

    /**
     * Gracefully stops accepting new connections, closes active sessions,
     * and awaits virtual thread termination.
     */
    public synchronized void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        log.info("Shutting down JCacheDB TCP Server...");

        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // Closing wakes acceptLoop.
            }
        }

        connectionManager.closeAll();

        if (clientExecutor != null) {
            clientExecutor.shutdown();
            try {
                if (!clientExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                    clientExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                clientExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        if (acceptThread != null) {
            try {
                acceptThread.join(2_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        log.info("JCacheDB TCP Server stopped cleanly.");
    }

    public boolean isRunning() {
        return running.get();
    }

    /**
     * Returns the actual bound TCP port (useful when started with port {@code 0}).
     *
     * @return local port or {@code -1} if not bound
     */
    public int getLocalPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : -1;
    }

    public ConnectionManager getConnectionManager() {
        return connectionManager;
    }

    public RequestDispatcher getDispatcher() {
        return dispatcher;
    }

    @Override
    public void close() {
        stop();
    }
}
