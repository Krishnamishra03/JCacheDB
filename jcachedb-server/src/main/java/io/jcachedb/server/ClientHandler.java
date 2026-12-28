package io.jcachedb.server;

import io.jcachedb.server.tx.TransactionState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * Handles a single client TCP connection on a Java 21 virtual thread.
 *
 * <p>Reads bytes incrementally into a bounded buffer to handle fragmented TCP reads,
 * multiple commands in a single packet (pipelining), and oversized request protection.
 */
public final class ClientHandler implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(ClientHandler.class);

    private final ClientSession session;
    private final ConnectionManager connectionManager;
    private final RequestDispatcher dispatcher;
    private final int maxRequestBytes;

    /**
     * Creates a handler bound to an accepted client session.
     *
     * @param session           active session to service
     * @param connectionManager manager to unregister the session upon exit
     * @param dispatcher        command dispatcher
     * @param maxRequestBytes   maximum permitted request line length in bytes
     */
    public ClientHandler(
            ClientSession session,
            ConnectionManager connectionManager,
            RequestDispatcher dispatcher,
            int maxRequestBytes
    ) {
        this.session = session;
        this.connectionManager = connectionManager;
        this.dispatcher = dispatcher;
        this.maxRequestBytes = maxRequestBytes;
    }

    @Override
    public void run() {
        Socket socket = session.getSocket();
        try (BufferedInputStream in = new BufferedInputStream(socket.getInputStream(), 8192);
             ResponseWriter writer = new ResponseWriter(socket.getOutputStream())) {

            ByteArrayOutputStream lineBuffer = new ByteArrayOutputStream(256);
            TransactionState txState = new TransactionState();
            boolean skippingOversized = false;

            int b;
            while (!session.isClosed() && (b = in.read()) != -1) {
                if (b == '\n') {
                    if (skippingOversized) {
                        skippingOversized = false;
                        lineBuffer.reset();
                        writer.writeLine("-ERR request exceeds maximum allowed size of " + maxRequestBytes + " bytes");
                        continue;
                    }
                    String line = extractLine(lineBuffer);
                    lineBuffer.reset();

                    RequestDispatcher.DispatchResult result = dispatcher.dispatch(line, txState);
                    session.recordCommand(result.commandName(), System.currentTimeMillis());
                    writer.writeLine(result.response());

                    if (result.closeAfter()) {
                        break;
                    }
                } else if (b != '\r') {
                    if (skippingOversized) {
                        continue;
                    }
                    if (lineBuffer.size() >= maxRequestBytes) {
                        skippingOversized = true;
                        lineBuffer.reset();
                        log.warn("Oversized request from client id={} remote={} (> {} bytes)",
                                session.getId(), session.getRemoteAddress(), maxRequestBytes);
                        continue;
                    }
                    lineBuffer.write(b);
                }
            }
        } catch (SocketTimeoutException e) {
            log.info("Closing idle client id={} remote={}", session.getId(), session.getRemoteAddress());
        } catch (IOException e) {
            if (!session.isClosed()) {
                log.debug("Client connection I/O error id={} remote={}: {}",
                        session.getId(), session.getRemoteAddress(), e.getMessage());
            }
        } catch (RuntimeException e) {
            log.error("Unexpected error handling client id={} remote={}",
                    session.getId(), session.getRemoteAddress(), e);
        } finally {
            connectionManager.unregister(session);
        }
    }

    private static String extractLine(ByteArrayOutputStream buffer) {
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
