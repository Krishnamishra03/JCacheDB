package io.jcachedb.cli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Lightweight TCP client used by {@link JCacheDbCli} with timing and reconnect support.
 */
public final class CliClient implements AutoCloseable {

    private static final int CONNECT_TIMEOUT_MILLIS = 3_000;
    private static final int READ_TIMEOUT_MILLIS = 10_000;

    private final String host;
    private final int port;
    private Socket socket;
    private OutputStream out;
    private BufferedReader in;

    /**
     * Execution reply paired with round-trip latency in nanoseconds.
     *
     * @param response  server reply line
     * @param elapsedMs elapsed round-trip duration in milliseconds
     */
    public record TimedResponse(String response, double elapsedMs) {
    }

    public CliClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Opens a TCP connection to the configured server.
     *
     * @throws IOException if the connection fails
     */
    public void connect() throws IOException {
        close();
        Socket s = new Socket();
        s.setTcpNoDelay(true);
        s.setSoTimeout(READ_TIMEOUT_MILLIS);
        s.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS);
        this.socket = s;
        this.out = s.getOutputStream();
        this.in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
    }

    /**
     * Sends a single command line and waits for one line response.
     *
     * @param command command line (without CR/LF)
     * @return timed response from the server
     * @throws IOException if the connection is closed or fails
     */
    public TimedResponse send(String command) throws IOException {
        if (!isConnected()) {
            throw new IOException("Not connected to server");
        }
        long startNanos = System.nanoTime();
        out.write((command + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        String line = in.readLine();
        double elapsedMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        if (line == null) {
            close();
            throw new IOException("Server closed the connection");
        }
        return new TimedResponse(line, elapsedMs);
    }

    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    @Override
    public void close() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Ignore close failures during teardown.
            }
            socket = null;
            out = null;
            in = null;
        }
    }
}
