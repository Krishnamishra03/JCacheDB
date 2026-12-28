package io.jcachedb.server.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages user authentication (PBKDF2WithHmacSHA256 salted password hashes),
 * constant-time verification, role-based access control (RBAC), and brute-force lockout.
 */
public final class AuthManager {

    public enum Role {
        ADMIN,
        READ_WRITE,
        READ_ONLY
    }

    private record UserAccount(String username, byte[] salt, byte[] passwordHash, Role role) {
    }

    private static final int ITERATIONS = 120_000;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int MAX_TRACKED_FAILED_USERS = 10_000;
    private static final Set<String> READ_ONLY_COMMANDS = Set.of(
            "PING", "ECHO", "QUIT", "GET", "MGET", "STRLEN", "EXISTS", "TTL", "PTTL", "TYPE",
            "DBSIZE", "TIME", "INFO", "LLEN", "LRANGE", "SMEMBERS", "SISMEMBER", "SCARD",
            "SUNION", "SINTER", "HGET", "HGETALL", "HEXISTS", "HLEN", "ZRANGE", "ZSCORE", "ZRANK", "ZCARD"
    );
    private static final Set<String> ADMIN_ONLY_COMMANDS = Set.of("FLUSHDB", "FLUSHALL", "SAVE", "BGSAVE");

    private final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<String, UserAccount> users = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicInteger> failedAttempts = new ConcurrentHashMap<>();

    /**
     * Registers or updates a user with a freshly salted PBKDF2 hash.
     *
     * @param username account name
     * @param password plaintext password (immediately hashed; never retained)
     * @param role     RBAC role
     */
    public void addUser(String username, char[] password, Role role) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        byte[] hash = hashPassword(password, salt);
        users.put(username, new UserAccount(username, salt, hash, role));
        failedAttempts.remove(username);
    }

    /**
     * Authenticates a user using constant-time hash comparison and lockout enforcement.
     *
     * @param username account name
     * @param password supplied password
     * @return authenticated {@link Role}, or {@code null} if rejected/locked
     */
    public Role authenticate(String username, char[] password) {
        if (failedAttempts.size() >= MAX_TRACKED_FAILED_USERS && !failedAttempts.containsKey(username)) {
            return null;
        }
        AtomicInteger attempts = failedAttempts.computeIfAbsent(username, k -> new AtomicInteger(0));
        if (attempts.get() >= MAX_FAILED_ATTEMPTS) {
            return null;
        }
        UserAccount account = users.get(username);
        if (account == null) {
            attempts.incrementAndGet();
            return null;
        }
        byte[] candidate = hashPassword(password, account.salt());
        if (MessageDigest.isEqual(candidate, account.passwordHash())) {
            attempts.set(0);
            return account.role();
        }
        attempts.incrementAndGet();
        return null;
    }

    /**
     * Returns whether the given {@code role} is authorized to execute {@code commandName}.
     *
     * @param role        user role
     * @param commandName command name
     * @return {@code true} if allowed, {@code false} if denied
     */
    public boolean isAuthorized(Role role, String commandName) {
        String cmd = commandName.toUpperCase(Locale.ROOT);
        if (ADMIN_ONLY_COMMANDS.contains(cmd)) {
            return role == Role.ADMIN;
        }
        if (READ_ONLY_COMMANDS.contains(cmd)) {
            return true;
        }
        return role == Role.ADMIN || role == Role.READ_WRITE;
    }

    public static String redactPassword(String commandLine) {
        if (commandLine != null && commandLine.toUpperCase(Locale.ROOT).startsWith("AUTH")) {
            return "AUTH [REDACTED]";
        }
        return commandLine;
    }

    private static byte[] hashPassword(char[] password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH_BITS);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 hashing failed", e);
        }
    }

    public String getStoredHashPreview(String username) {
        UserAccount account = users.get(username);
        return account == null ? null : Base64.getEncoder().encodeToString(account.passwordHash());
    }
}
