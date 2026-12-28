package io.jcachedb.server.security;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.server.ServerConfig;
import io.jcachedb.server.TCPServer;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class TcpAuthEnforcementTest {

    @Test
    void shouldEnforceAuthAndRbacOverLiveTcp() throws Exception {
        AuthManager auth = new AuthManager();
        auth.addUser("admin", "AdminPass!1".toCharArray(), AuthManager.Role.ADMIN);
        auth.addUser("reader", "ReadPass!2".toCharArray(), AuthManager.Role.READ_ONLY);

        ServerConfig config = new ServerConfig("127.0.0.1", 0, 50, 5_000, 4096);
        try (TCPServer server = new TCPServer(config, new InMemoryStorageEngine())) {
            server.getDispatcher().setAuthManager(auth);
            server.start();

            try (Socket s = new Socket("127.0.0.1", server.getLocalPort());
                 OutputStream out = s.getOutputStream();
                 BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {

                assertThat(send(out, in, "PING")).isEqualTo("PONG");
                assertThat(send(out, in, "SET k v")).startsWith("-NOAUTH");
                assertThat(send(out, in, "AUTH admin wrong")).startsWith("-WRONGPASS");

                // Read-only user can GET but cannot SET
                assertThat(send(out, in, "AUTH reader ReadPass!2")).isEqualTo("OK");
                assertThat(send(out, in, "SET k v")).startsWith("-NOPERM");
                assertThat(send(out, in, "GET k")).isEqualTo("NIL");

                // Admin can SET and FLUSHDB
                assertThat(send(out, in, "AUTH admin AdminPass!1")).isEqualTo("OK");
                assertThat(send(out, in, "SET k secret-value")).isEqualTo("OK");
                assertThat(send(out, in, "GET k")).isEqualTo("secret-value");
                assertThat(send(out, in, "FLUSHDB")).isEqualTo("OK");
            }
        }
    }

    private static String send(OutputStream out, BufferedReader in, String cmd) throws Exception {
        out.write((cmd + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        return in.readLine();
    }
}
