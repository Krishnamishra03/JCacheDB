package io.jcachedb.client;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.server.ServerConfig;
import io.jcachedb.server.TCPServer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JCacheClientIntegrationTest {

    @Test
    void shouldRejectCrLfCommandInjection() {
        try (JCacheClient client = new JCacheClient("127.0.0.1", 7379)) {
            assertThatThrownBy(() -> client.set("k", "v\r\nFLUSHDB"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("CR or LF");
            assertThatThrownBy(() -> client.execute("PING\nFLUSHALL"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("CR or LF");
        }
    }

    @Test
    void shouldExecuteSyncAndAsyncSdkOperationsOverPooledTcpConnections() throws Exception {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 50, 5_000, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            try (JCacheClient client = new JCacheClient("127.0.0.1", server.getLocalPort())) {
                assertThat(client.ping()).isEqualTo("PONG");
                client.set("username", "Krishna");
                assertThat(client.get("username")).isEqualTo("Krishna");
                client.setEx("session", 60, "active");
                assertThat(client.get("session")).isEqualTo("active");
                assertThat(client.increment("counter")).isEqualTo(1L);
                assertThat(client.incrementAsync("counter").get()).isEqualTo(2L);
                client.setAsync("city", "Indore").get();
                assertThat(client.getAsync("city").get()).isEqualTo("Indore");
                assertThat(client.exists("username")).isTrue();
                assertThat(client.delete("username")).isTrue();
                assertThat(client.get("username")).isNull();
                assertThat(client.dbSize()).isEqualTo(3L);
            }
        }
    }
}
