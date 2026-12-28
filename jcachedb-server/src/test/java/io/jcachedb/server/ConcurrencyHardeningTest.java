package io.jcachedb.server;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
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
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class ConcurrencyHardeningTest {

    /**
     * Mandatory concurrency scenario:
     * 100 concurrent TCP clients, each executing INCR counter 1000 times -> exactly 100000.
     * Pipelined in batches of 50 to exercise high-throughput concurrent contention cleanly.
     */
    @RepeatedTest(3)
    void hundredConcurrentClientsIncrementCounterToExactly100000() throws Exception {
        final int clients = 100;
        final int incrementsPerClient = 1_000;
        final int batchSize = 50;

        InMemoryStorageEngine engine = new InMemoryStorageEngine();
        engine.set("counter", "0");

        ServerConfig config = new ServerConfig("127.0.0.1", 0, 500, 10_000, 4096);
        try (TCPServer server = new TCPServer(config, engine)) {
            server.start();
            int port = server.getLocalPort();

            CountDownLatch ready = new CountDownLatch(clients);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>(clients);

            byte[] batchPayload = "INCR counter\r\n".repeat(batchSize).getBytes(StandardCharsets.UTF_8);

            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int c = 0; c < clients; c++) {
                    futures.add(executor.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            try (Socket socket = new Socket("127.0.0.1", port);
                                 OutputStream out = socket.getOutputStream();
                                 BufferedReader in = new BufferedReader(
                                         new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                                int batches = incrementsPerClient / batchSize;
                                for (int b = 0; b < batches; b++) {
                                    out.write(batchPayload);
                                    out.flush();
                                    for (int r = 0; r < batchSize; r++) {
                                        String line = in.readLine();
                                        assertThat(line).isNotNull();
                                    }
                                }
                            }
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }));
                }

                ready.await();
                start.countDown();
                for (Future<?> f : futures) {
                    f.get();
                }
            }

            assertThat(engine.getString("counter")).contains("100000");
        }
    }

    @Test
    void shouldHandleSimultaneousSetGetDelExpireAndRenameWithoutDeadlock() throws Exception {
        InMemoryStorageEngine engine = new InMemoryStorageEngine();
        int workers = 8;
        int iterations = 1_000;
        CountDownLatch start = new CountDownLatch(1);
        AtomicBoolean failed = new AtomicBoolean(false);
        List<Future<?>> futures = new ArrayList<>();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // SET + GET
            futures.add(executor.submit(() -> runWorker(start, failed, () -> {
                for (int i = 0; i < iterations; i++) {
                    engine.set("k:" + (i % 10), "v" + i);
                    engine.get("k:" + (i % 10));
                }
            })));
            // SET + DEL
            futures.add(executor.submit(() -> runWorker(start, failed, () -> {
                for (int i = 0; i < iterations; i++) {
                    String k = "d:" + (i % 10);
                    engine.set(k, "x");
                    engine.delete(k);
                }
            })));
            // SET + EXPIRE + active purge
            futures.add(executor.submit(() -> runWorker(start, failed, () -> {
                for (int i = 0; i < iterations; i++) {
                    String k = "e:" + (i % 10);
                    engine.set(k, "exp");
                    engine.expire(k, 5_000L);
                    if (i % 50 == 0) {
                        engine.purgeExpired(100);
                    }
                }
            })));
            // Opposite-direction RENAMEs (a -> b and b -> a)
            for (int r = 0; r < workers - 3; r++) {
                final String from = (r % 2 == 0) ? "swapA" : "swapB";
                final String to = (r % 2 == 0) ? "swapB" : "swapA";
                futures.add(executor.submit(() -> runWorker(start, failed, () -> {
                    for (int i = 0; i < iterations; i++) {
                        engine.set(from, "val" + i);
                        try {
                            engine.rename(from, to);
                        } catch (RuntimeException ignored) {
                            // Peer thread may have renamed it concurrently.
                        }
                    }
                })));
            }

            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertThat(failed.get()).isFalse();
    }

    private static void runWorker(CountDownLatch start, AtomicBoolean failed, Runnable body) {
        try {
            start.await();
            body.run();
        } catch (Throwable t) {
            failed.set(true);
            throw new RuntimeException(t);
        }
    }
}
