package io.jcachedb.admin;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jcachedb.client.JCacheClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

/**
 * Lightweight HTTP REST administration API bridging the web dashboard
 * and the JCacheDB TCP server without exposing raw database sockets to browsers.
 *
 * <p>Uses the JDK's built-in {@link HttpServer} with Java 21 virtual threads.
 */
public final class AdminApiServer implements AutoCloseable {

    private static final int MAX_REQUEST_BODY_BYTES = 64 * 1024;

    private final HttpServer httpServer;
    private final JCacheClient client;
    private final String allowedOrigin;

    public AdminApiServer(String bindHost, int port, String dbHost, int dbPort, String allowedOrigin) throws IOException {
        this.allowedOrigin = allowedOrigin;
        this.client = new JCacheClient(dbHost, dbPort);
        this.httpServer = HttpServer.create(new InetSocketAddress(bindHost, port), 64);
        this.httpServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        httpServer.createContext("/api/v1/health", this::handleHealth);
        httpServer.createContext("/api/v1/stats", this::handleStats);
        httpServer.createContext("/api/v1/commands/execute", this::handleExecute);
    }

    public void start() {
        httpServer.start();
    }

    public int getPort() {
        return httpServer.getAddress().getPort();
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) return;
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        try {
            String pong = client.ping();
            sendJson(exchange, 200, "{\"status\":\"UP\",\"db\":\"" + escapeJson(pong) + "\"}");
        } catch (RuntimeException e) {
            sendJson(exchange, 503, "{\"status\":\"DOWN\",\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private void handleStats(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) return;
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        try {
            long dbSize = client.dbSize();
            String info = client.execute("INFO");
            Runtime rt = Runtime.getRuntime();
            long jvmUsedBytes = rt.totalMemory() - rt.freeMemory();
            long jvmMaxBytes = rt.maxMemory();
            String json = "{\"status\":\"UP\",\"totalKeys\":" + dbSize
                    + ",\"jvmHeapUsedBytes\":" + jvmUsedBytes
                    + ",\"jvmHeapMaxBytes\":" + jvmMaxBytes
                    + ",\"info\":\"" + escapeJson(info) + "\"}";
            sendJson(exchange, 200, json);
        } catch (RuntimeException e) {
            sendJson(exchange, 503, "{\"status\":\"DOWN\",\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private void handleExecute(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) return;
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        byte[] rawBody = exchange.getRequestBody().readNBytes(MAX_REQUEST_BODY_BYTES + 1);
        if (rawBody.length > MAX_REQUEST_BODY_BYTES) {
            sendJson(exchange, 413, "{\"error\":\"Request body exceeds maximum allowed size\"}");
            return;
        }
        String body = new String(rawBody, StandardCharsets.UTF_8).trim();
        if (body.isEmpty()) {
            sendJson(exchange, 400, "{\"error\":\"Command body must not be empty\"}");
            return;
        }
        String command = extractCommand(body);
        if (command.isBlank()) {
            sendJson(exchange, 400, "{\"error\":\"Command must not be blank\"}");
            return;
        }
        if ("QUIT".equalsIgnoreCase(command.trim())) {
            sendJson(exchange, 400, "{\"error\":\"QUIT is not allowed over the Admin HTTP API\"}");
            return;
        }
        long start = System.nanoTime();
        try {
            String result = client.execute(command);
            double elapsedMs = (System.nanoTime() - start) / 1_000_000.0;
            String json = String.format(
                    "{\"command\":\"%s\",\"response\":\"%s\",\"elapsedMs\":%.3f}",
                    escapeJson(command), escapeJson(result), elapsedMs);
            sendJson(exchange, 200, json);
        } catch (RuntimeException e) {
            sendJson(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private boolean handleCorsPreflight(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", allowedOrigin);
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String extractCommand(String body) {
        if (body.startsWith("{") && body.contains("\"command\"")) {
            int keyIdx = body.indexOf("\"command\"");
            int colonIdx = body.indexOf(':', keyIdx + "\"command\"".length());
            if (colonIdx < 0) return "";
            int startQuote = body.indexOf('"', colonIdx + 1);
            if (startQuote < 0) return "";
            StringBuilder out = new StringBuilder();
            boolean escaped = false;
            for (int i = startQuote + 1; i < body.length(); i++) {
                char c = body.charAt(i);
                if (escaped) {
                    out.append(c);
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    return out.toString();
                } else {
                    out.append(c);
                }
            }
            return "";
        }
        return body;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    @Override
    public void close() {
        httpServer.stop(0);
        client.close();
    }

    public static void main(String[] args) throws Exception {
        String dbHost = args.length >= 1 ? args[0] : "127.0.0.1";
        int dbPort = args.length >= 2 ? Integer.parseInt(args[1]) : 7379;
        int apiPort = args.length >= 3 ? Integer.parseInt(args[2]) : 8080;
        String origin = System.getenv().getOrDefault("JCACHEDB_ALLOWED_ORIGIN", "http://localhost:3000");

        AdminApiServer api = new AdminApiServer("127.0.0.1", apiPort, dbHost, dbPort, origin);
        api.start();
        System.out.println("JCacheDB Admin API listening on http://127.0.0.1:" + apiPort);
    }
}
