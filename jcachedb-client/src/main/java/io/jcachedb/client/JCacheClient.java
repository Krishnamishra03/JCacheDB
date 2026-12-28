package io.jcachedb.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reusable Java client SDK for JCacheDB with bounded connection pooling,
 * explicit timeouts, synchronous operations, and {@link CompletableFuture} async methods.
 *
 * <p>Does not automatically retry non-idempotent commands when the execution outcome
 * is unknown after a network failure.
 */
public final class JCacheClient implements AutoCloseable {

    private static final int DEFAULT_POOL_SIZE = 8;
    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 3_000;
    private static final int DEFAULT_READ_TIMEOUT_MS = 5_000;

    private final String host;
    private final int port;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;
    private final BlockingQueue<PooledConnection> pool;
    private final ExecutorService asyncExecutor;

    private static final class PooledConnection implements AutoCloseable {
        final Socket socket;
        final OutputStream out;
        final BufferedReader in;

        PooledConnection(Socket socket) throws IOException {
            this.socket = socket;
            this.out = socket.getOutputStream();
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        }

        String send(String command) throws IOException {
            out.write((command + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            String reply = in.readLine();
            if (reply == null) {
                throw new IOException("Server closed connection unexpectedly");
            }
            return reply;
        }

        boolean isAlive() {
            return !socket.isClosed() && socket.isConnected();
        }

        @Override
        public void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Ignore teardown error.
            }
        }
    }

    public JCacheClient(String host, int port) {
        this(host, port, DEFAULT_POOL_SIZE, DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS);
    }

    public JCacheClient(String host, int port, int maxPoolSize, int connectTimeoutMillis, int readTimeoutMillis) {
        this.host = host;
        this.port = port;
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.readTimeoutMillis = readTimeoutMillis;
        this.pool = new ArrayBlockingQueue<>(maxPoolSize);
        this.asyncExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }

    public String ping() {
        return execute("PING");
    }

    public void set(String key, String value) {
        String reply = execute("SET " + quoteIfNeeded(key) + " " + quoteIfNeeded(value));
        ensureOk(reply);
    }

    public void setEx(String key, long seconds, String value) {
        String reply = execute("SET " + quoteIfNeeded(key) + " " + quoteIfNeeded(value) + " EX " + seconds);
        ensureOk(reply);
    }

    public String get(String key) {
        String reply = execute("GET " + quoteIfNeeded(key));
        checkError(reply);
        return "NIL".equals(reply) ? null : reply;
    }

    public long increment(String key) {
        String reply = execute("INCR " + quoteIfNeeded(key));
        checkError(reply);
        return Long.parseLong(reply);
    }

    public boolean delete(String key) {
        String reply = execute("DEL " + quoteIfNeeded(key));
        checkError(reply);
        return "1".equals(reply);
    }

    public boolean exists(String key) {
        String reply = execute("EXISTS " + quoteIfNeeded(key));
        checkError(reply);
        return "1".equals(reply);
    }

    public long dbSize() {
        String reply = execute("DBSIZE");
        checkError(reply);
        return Long.parseLong(reply);
    }

    public CompletableFuture<Void> setAsync(String key, String value) {
        return CompletableFuture.runAsync(() -> set(key, value), asyncExecutor);
    }

    public CompletableFuture<String> getAsync(String key) {
        return CompletableFuture.supplyAsync(() -> get(key), asyncExecutor);
    }

    public CompletableFuture<Long> incrementAsync(String key) {
        return CompletableFuture.supplyAsync(() -> increment(key), asyncExecutor);
    }

    public String execute(String command) {
        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException("Command must not be null or blank");
        }
        if (command.indexOf('\r') >= 0 || command.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Command must not contain CR or LF characters");
        }
        PooledConnection conn = borrowConnection();
        boolean healthy = true;
        try {
            return conn.send(command);
        } catch (IOException e) {
            healthy = false;
            throw new RuntimeException("JCacheDB command failed: " + e.getMessage(), e);
        } finally {
            if (healthy && conn.isAlive()) {
                if (!pool.offer(conn)) {
                    conn.close();
                }
            } else {
                conn.close();
            }
        }
    }

    private PooledConnection borrowConnection() {
        PooledConnection pooled = pool.poll();
        while (pooled != null && !pooled.isAlive()) {
            pooled.close();
            pooled = pool.poll();
        }
        if (pooled != null) {
            return pooled;
        }
        try {
            Socket socket = new Socket();
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(readTimeoutMillis);
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMillis);
            return new PooledConnection(socket);
        } catch (IOException e) {
            throw new RuntimeException("Failed to connect to JCacheDB at " + host + ":" + port, e);
        }
    }

    private static void ensureOk(String reply) {
        checkError(reply);
        if (!"OK".equals(reply)) {
            throw new IllegalStateException("Expected OK but received: " + reply);
        }
    }

    private static void checkError(String reply) {
        if (reply != null && reply.startsWith("-ERR")) {
            throw new IllegalStateException(reply);
        }
    }

    private static String quoteIfNeeded(String token) {
        if (token == null) {
            throw new IllegalArgumentException("Argument must not be null");
        }
        if (token.indexOf('\r') >= 0 || token.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Argument must not contain CR or LF characters");
        }
        if (token.indexOf(' ') >= 0 || token.indexOf('"') >= 0) {
            return "\"" + token.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        }
        return token;
    }

    @Override
    public void close() {
        asyncExecutor.shutdownNow();
        PooledConnection conn;
        while ((conn = pool.poll()) != null) {
            conn.close();
        }
    }
}
