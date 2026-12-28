package io.jcachedb.server;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class TCPServerIntegrationTest {

    @Test
    void shouldHandleBasicCommandsAndQuit() throws IOException {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 100, 5_000, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
                 OutputStream out = socket.getOutputStream();
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

                assertThat(sendAndRead(out, in, "PING")).isEqualTo("PONG");
                assertThat(sendAndRead(out, in, "PING hi")).isEqualTo("hi");
                assertThat(sendAndRead(out, in, "ECHO hello world")).isEqualTo("hello world");
                assertThat(sendAndRead(out, in, "SET name Krishna")).isEqualTo("OK");
                assertThat(sendAndRead(out, in, "GET name")).isEqualTo("Krishna");
                assertThat(sendAndRead(out, in, "SET city Indore")).isEqualTo("OK");
                assertThat(sendAndRead(out, in, "EXISTS name city missing")).isEqualTo("2");
                assertThat(sendAndRead(out, in, "DEL name")).isEqualTo("1");
                assertThat(sendAndRead(out, in, "GET name")).isEqualTo("NIL");
                assertThat(sendAndRead(out, in, "DBSIZE")).isEqualTo("1");
                assertThat(sendAndRead(out, in, "UNKNOWN")).startsWith("-ERR");
                assertThat(sendAndRead(out, in, "QUIT")).isEqualTo("OK");
                assertThat(in.readLine()).isNull();
            }
        }
    }

    @Test
    void shouldHandleFragmentedTcpReadsAndPipelining() throws IOException {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 100, 5_000, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
                 OutputStream out = socket.getOutputStream();
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

                // Fragmented write of a single command
                byte[] fragmented = "SET frag value123\r\n".getBytes(StandardCharsets.UTF_8);
                for (byte b : fragmented) {
                    out.write(b);
                    out.flush();
                }
                assertThat(in.readLine()).isEqualTo("OK");

                // Multiple commands pipelined in one packet
                String pipeline = "GET frag\r\nPING\r\nDBSIZE\r\n";
                out.write(pipeline.getBytes(StandardCharsets.UTF_8));
                out.flush();

                assertThat(in.readLine()).isEqualTo("value123");
                assertThat(in.readLine()).isEqualTo("PONG");
                assertThat(in.readLine()).isEqualTo("1");
            }
        }
    }

    @Test
    void shouldSupportManyConcurrentClients() throws Exception {
        int clients = 50;
        InMemoryStorageEngine engine = new InMemoryStorageEngine();
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 200, 5_000, 4096);

        try (TCPServer server = new TCPServer(config, engine)) {
            server.start();
            int port = server.getLocalPort();
            CountDownLatch ready = new CountDownLatch(clients);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>();

            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int i = 0; i < clients; i++) {
                    final int clientId = i;
                    futures.add(executor.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            try (Socket socket = new Socket("127.0.0.1", port);
                                 OutputStream out = socket.getOutputStream();
                                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                                for (int k = 0; k < 10; k++) {
                                    String key = "c" + clientId + ":k" + k;
                                    String val = "v" + k;
                                    assertThat(sendAndRead(out, in, "SET " + key + " " + val)).isEqualTo("OK");
                                    assertThat(sendAndRead(out, in, "GET " + key)).isEqualTo(val);
                                }
                            }
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }));
                }

                ready.await();
                start.countDown();
                for (Future<?> future : futures) {
                    future.get();
                }
            }

            assertThat(engine.size()).isEqualTo(clients * 10);
        }
    }

    @Test
    void shouldEnforceMaxConnectionsLimit() throws Exception {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 2, 5_000, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            int port = server.getLocalPort();

            try (Socket s1 = new Socket("127.0.0.1", port);
                 Socket s2 = new Socket("127.0.0.1", port);
                 OutputStream o1 = s1.getOutputStream();
                 BufferedReader i1 = new BufferedReader(new InputStreamReader(s1.getInputStream(), StandardCharsets.UTF_8));
                 OutputStream o2 = s2.getOutputStream();
                 BufferedReader i2 = new BufferedReader(new InputStreamReader(s2.getInputStream(), StandardCharsets.UTF_8))) {

                // Ensure both sessions are registered before connecting the 3rd client
                assertThat(sendAndRead(o1, i1, "PING")).isEqualTo("PONG");
                assertThat(sendAndRead(o2, i2, "PING")).isEqualTo("PONG");

                try (Socket s3 = new Socket("127.0.0.1", port);
                     BufferedReader i3 = new BufferedReader(new InputStreamReader(s3.getInputStream(), StandardCharsets.UTF_8))) {
                    assertThat(i3.readLine()).isEqualTo("-ERR max number of clients reached");
                }
            }
        }
    }

    @Test
    void shouldRejectOversizedRequestAndStayHealthy() throws IOException {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 10, 5_000, 32);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
                 OutputStream out = socket.getOutputStream();
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

                String oversized = "SET big " + "x".repeat(100);
                assertThat(sendAndRead(out, in, oversized)).startsWith("-ERR request exceeds maximum");
                // Connection remains usable after rejecting oversized frame
                assertThat(sendAndRead(out, in, "PING")).isEqualTo("PONG");
            }
        }
    }

    @Test
    void shouldCloseIdleClientAfterTimeout() throws IOException {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 10, 200, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                socket.setSoTimeout(2_000);
                assertThat(in.readLine()).isNull();
            }
        }
    }

    private static String sendAndRead(OutputStream out, BufferedReader in, String command) throws IOException {
        out.write((command + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        return in.readLine();
    }
}
