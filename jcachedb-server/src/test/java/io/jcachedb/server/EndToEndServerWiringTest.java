package io.jcachedb.server;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.monitoring.MetricsCollector;
import io.jcachedb.server.pubsub.Subscriber;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class EndToEndServerWiringTest {

    @Test
    void shouldExecuteTransactionsPublishAndRecordRealMetricsOverTcp() throws Exception {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 50, 5_000, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            Subscriber sub = new Subscriber("sub-1", 10);
            server.getDispatcher().getPubSubManager().subscribe(sub, "events");

            try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
                 OutputStream out = socket.getOutputStream();
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

                // Transaction over real TCP
                assertThat(send(out, in, "MULTI")).isEqualTo("OK");
                assertThat(send(out, in, "SET txkey 10")).isEqualTo("QUEUED");
                assertThat(send(out, in, "INCR txkey")).isEqualTo("QUEUED");
                assertThat(send(out, in, "EXEC")).isEqualTo("OK 11");

                // Real cache hit & miss
                assertThat(send(out, in, "GET txkey")).isEqualTo("11");
                assertThat(send(out, in, "GET missingkey")).isEqualTo("NIL");

                // Live PUBLISH over TCP
                assertThat(send(out, in, "PUBLISH events order-created")).isEqualTo("1");
                assertThat(sub.poll().payload()).isEqualTo("order-created");
            }

            MetricsCollector metrics = server.getDispatcher().getMetrics();
            assertThat(metrics.getTotalRequests()).isEqualTo(7L);
            assertThat(metrics.getHitRatio()).isEqualTo(0.5);
            assertThat(metrics.toPrometheusText()).contains("jcachedb_requests_total 7");
        }
    }

    private static String send(OutputStream out, BufferedReader in, String cmd) throws Exception {
        out.write((cmd + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        return in.readLine();
    }
}
