package io.jcachedb.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.Socket;
import java.util.Collection;
import java.util.Collections;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tracks active {@link ClientSession} instances and enforces the server connection limit.
 */
public final class ConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(ConnectionManager.class);

    private final int maxConnections;
    private final ConcurrentHashMap<Long, ClientSession> sessions;
    private final AtomicInteger activeCount;
    private final AtomicLong idSequence;

    /**
     * Creates a new connection manager enforcing {@code maxConnections}.
     *
     * @param maxConnections maximum simultaneous active sessions
     */
    public ConnectionManager(int maxConnections) {
        this.maxConnections = maxConnections;
        this.sessions = new ConcurrentHashMap<>();
        this.activeCount = new AtomicInteger(0);
        this.idSequence = new AtomicLong(0L);
    }

    /**
     * Attempts to register a new accepted client socket if capacity allows.
     *
     * @param socket    accepted TCP socket
     * @param nowMillis current epoch timestamp in milliseconds
     * @return the registered session, or empty if {@code maxConnections} has been reached
     */
    public Optional<ClientSession> tryRegister(Socket socket, long nowMillis) {
        while (true) {
            int current = activeCount.get();
            if (current >= maxConnections) {
                return Optional.empty();
            }
            if (activeCount.compareAndSet(current, current + 1)) {
                long id = idSequence.incrementAndGet();
                ClientSession session = new ClientSession(id, socket, nowMillis);
                sessions.put(id, session);
                log.debug("Client connected id={} remote={} active={}", id, session.getRemoteAddress(), current + 1);
                return Optional.of(session);
            }
        }
    }

    /**
     * Removes and closes the given session if it is currently registered.
     *
     * @param session session to unregister
     */
    public void unregister(ClientSession session) {
        if (session == null) {
            return;
        }
        if (sessions.remove(session.getId()) != null) {
            int remaining = activeCount.decrementAndGet();
            log.debug("Client disconnected id={} remote={} active={}",
                    session.getId(), session.getRemoteAddress(), remaining);
        }
        session.close();
    }

    /**
     * Returns the number of currently active client connections.
     *
     * @return active connection count
     */
    public int getActiveCount() {
        return activeCount.get();
    }

    /**
     * Returns an unmodifiable snapshot view of currently active sessions.
     *
     * @return active sessions collection
     */
    public Collection<ClientSession> getActiveSessions() {
        return Collections.unmodifiableCollection(sessions.values());
    }

    /**
     * Closes and removes all active client sessions (used during graceful shutdown).
     */
    public void closeAll() {
        for (ClientSession session : sessions.values()) {
            unregister(session);
        }
    }
}
