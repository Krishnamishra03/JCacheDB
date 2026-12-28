package io.jcachedb.server;

import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tracks metadata and socket lifecycle for a single connected TCP client.
 */
public final class ClientSession implements AutoCloseable {

    private final long id;
    private final Socket socket;
    private final String remoteAddress;
    private final long connectedAtMillis;
    private final AtomicLong lastActiveAtMillis;
    private final AtomicLong requestsProcessed;
    private final AtomicReference<String> lastCommand;
    private final AtomicBoolean closed;

    /**
     * Creates a new session wrapping an accepted client socket.
     *
     * @param id                unique monotonic session identifier
     * @param socket            accepted client TCP socket
     * @param connectedAtMillis connection timestamp in epoch milliseconds
     */
    public ClientSession(long id, Socket socket, long connectedAtMillis) {
        this.id = id;
        this.socket = socket;
        this.remoteAddress = socket.getRemoteSocketAddress() != null
                ? socket.getRemoteSocketAddress().toString()
                : "unknown";
        this.connectedAtMillis = connectedAtMillis;
        this.lastActiveAtMillis = new AtomicLong(connectedAtMillis);
        this.requestsProcessed = new AtomicLong(0L);
        this.lastCommand = new AtomicReference<>("");
        this.closed = new AtomicBoolean(false);
    }

    public long getId() {
        return id;
    }

    public Socket getSocket() {
        return socket;
    }

    public String getRemoteAddress() {
        return remoteAddress;
    }

    public long getConnectedAtMillis() {
        return connectedAtMillis;
    }

    public long getLastActiveAtMillis() {
        return lastActiveAtMillis.get();
    }

    public long getRequestsProcessed() {
        return requestsProcessed.get();
    }

    public String getLastCommand() {
        return lastCommand.get();
    }

    public boolean isClosed() {
        return closed.get();
    }

    /**
     * Records execution of a command on this session.
     *
     * @param commandName command name (e.g. {@code GET}, {@code SET})
     * @param nowMillis   current timestamp in epoch milliseconds
     */
    public void recordCommand(String commandName, long nowMillis) {
        lastActiveAtMillis.set(nowMillis);
        requestsProcessed.incrementAndGet();
        lastCommand.set(commandName);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Socket may already be closed by peer or shutdown sequence.
            }
        }
    }
}
