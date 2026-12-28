package io.jcachedb.server;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Thread-safe buffered response writer for TCP client connections.
 *
 * <p>Uses {@code \r\n} line endings and flushes responses explicitly so pipelined
 * and interactive clients receive deterministic ordered replies.
 */
public final class ResponseWriter implements AutoCloseable {

    private static final byte[] CRLF = new byte[]{'\r', '\n'};
    private final BufferedOutputStream out;

    /**
     * Wraps a client socket's output stream.
     *
     * @param outputStream underlying socket output stream
     */
    public ResponseWriter(OutputStream outputStream) {
        this.out = new BufferedOutputStream(outputStream, 8192);
    }

    /**
     * Writes a single line response followed by {@code \r\n} and flushes the buffer.
     *
     * @param line response text
     * @throws IOException if writing to the socket fails
     */
    public synchronized void writeLine(String line) throws IOException {
        out.write(line.getBytes(StandardCharsets.UTF_8));
        out.write(CRLF);
        out.flush();
    }

    @Override
    public synchronized void close() throws IOException {
        out.close();
    }
}
