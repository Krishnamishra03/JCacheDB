package io.jcachedb.server;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class MultiDatabaseTcpTest {

    @Test
    void shouldIsolateMultipleDatabasesOverLiveTcp() throws Exception {
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 50, 5_000, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.start();
            try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
                 OutputStream out = socket.getOutputStream();
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

                assertThat(send(out, in, "CREATE DATABASE agridoot")).isEqualTo("OK");
                assertThat(send(out, in, "CREATE DATABASE rapid")).isEqualTo("OK");
                assertThat(send(out, in, "SHOW DATABASES")).isEqualTo("agridoot default rapid");

                assertThat(send(out, in, "USE agridoot")).isEqualTo("OK");
                assertThat(send(out, in, "SET name Krishna")).isEqualTo("OK");
                assertThat(send(out, in, "GET name")).isEqualTo("Krishna");

                assertThat(send(out, in, "USE rapid")).isEqualTo("OK");
                assertThat(send(out, in, "GET name")).isEqualTo("NIL");
                assertThat(send(out, in, "SET city Indore")).isEqualTo("OK");
                assertThat(send(out, in, "DBSIZE")).isEqualTo("1");

                assertThat(send(out, in, "DROP DATABASE rapid")).isEqualTo("OK");
                assertThat(send(out, in, "SHOW DATABASES")).isEqualTo("agridoot default");
                assertThat(send(out, in, "DROP DATABASE default")).startsWith("-ERR");
                assertThat(send(out, in, "CREATE DATABASE ../bad")).startsWith("-ERR");
            }
        }
    }

    private static String send(OutputStream out, BufferedReader in, String cmd) throws Exception {
        out.write((cmd + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        return in.readLine();
    }
}
