package io.jcachedb.admin;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.server.ServerConfig;
import io.jcachedb.server.TCPServer;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

class AdminApiServerIntegrationTest {

    @Test
    void shouldServeHealthStatsAndExecuteCommandsAgainstLiveServer() throws Exception {
        ServerConfig dbConfig = new ServerConfig("127.0.0.1", 0, 50, 5_000, 4096);
        try (TCPServer db = new TCPServer(dbConfig, new InMemoryStorageEngine())) {
            db.start();
            try (AdminApiServer api = new AdminApiServer("127.0.0.1", 0, "127.0.0.1", db.getLocalPort(), "*")) {
                api.start();
                HttpClient http = HttpClient.newHttpClient();
                String base = "http://127.0.0.1:" + api.getPort();

                HttpResponse<String> health = http.send(
                        HttpRequest.newBuilder(URI.create(base + "/api/v1/health")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(health.statusCode()).isEqualTo(200);
                assertThat(health.body()).contains("\"status\":\"UP\"").contains("\"db\":\"PONG\"");

                HttpResponse<String> execSet = http.send(
                        HttpRequest.newBuilder(URI.create(base + "/api/v1/commands/execute"))
                                .POST(HttpRequest.BodyPublishers.ofString("{\"command\":\"SET city Indore\"}"))
                                .header("Content-Type", "application/json")
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(execSet.statusCode()).isEqualTo(200);
                assertThat(execSet.body()).contains("\"response\":\"OK\"");

                HttpResponse<String> stats = http.send(
                        HttpRequest.newBuilder(URI.create(base + "/api/v1/stats")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(stats.statusCode()).isEqualTo(200);
                assertThat(stats.body()).contains("\"totalKeys\":1");

                // Regression: QUIT rejected over Admin API
                HttpResponse<String> quitResp = http.send(
                        HttpRequest.newBuilder(URI.create(base + "/api/v1/commands/execute"))
                                .POST(HttpRequest.BodyPublishers.ofString("{\"command\":\"QUIT\"}"))
                                .header("Content-Type", "application/json")
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(quitResp.statusCode()).isEqualTo(400);

                // Regression: Oversized body rejected with 413
                String huge = "{\"command\":\"SET x " + "a".repeat(70_000) + "\"}";
                HttpResponse<String> bigResp = http.send(
                        HttpRequest.newBuilder(URI.create(base + "/api/v1/commands/execute"))
                                .POST(HttpRequest.BodyPublishers.ofString(huge))
                                .header("Content-Type", "application/json")
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(bigResp.statusCode()).isEqualTo(413);
            }
        }
    }
}
