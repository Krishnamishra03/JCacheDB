package io.jcachedb.server.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthManagerTest {

    @Test
    void shouldHashPasswordsEnforceRbacAndLockOutAfterFailedAttempts() {
        AuthManager auth = new AuthManager();
        auth.addUser("admin", "StrongPass!1".toCharArray(), AuthManager.Role.ADMIN);
        auth.addUser("reader", "ReadOnly!2".toCharArray(), AuthManager.Role.READ_ONLY);

        assertThat(auth.getStoredHashPreview("admin")).isNotNull().doesNotContain("StrongPass");
        assertThat(auth.authenticate("admin", "StrongPass!1".toCharArray())).isEqualTo(AuthManager.Role.ADMIN);
        assertThat(auth.isAuthorized(AuthManager.Role.ADMIN, "FLUSHDB")).isTrue();
        assertThat(auth.isAuthorized(AuthManager.Role.READ_ONLY, "GET")).isTrue();
        assertThat(auth.isAuthorized(AuthManager.Role.READ_ONLY, "SET")).isFalse();
        assertThat(auth.isAuthorized(AuthManager.Role.READ_WRITE, "FLUSHALL")).isFalse();
        assertThat(AuthManager.redactPassword("AUTH secret123")).isEqualTo("AUTH [REDACTED]");

        // 5 failed attempts lock out the account
        for (int i = 0; i < 5; i++) {
            assertThat(auth.authenticate("reader", "wrong".toCharArray())).isNull();
        }
        assertThat(auth.authenticate("reader", "ReadOnly!2".toCharArray())).isNull();
    }
}
