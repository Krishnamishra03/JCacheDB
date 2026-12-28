package io.jcachedb.server;

import io.jcachedb.core.db.DatabaseManager;
import io.jcachedb.core.exception.InvalidArgumentException;
import io.jcachedb.core.storage.StorageEngine;
import io.jcachedb.monitoring.MetricsCollector;
import io.jcachedb.server.command.CommandContext;
import io.jcachedb.server.command.CommandExecutor;
import io.jcachedb.server.command.CommandRegistry;
import io.jcachedb.server.command.CommandResult;
import io.jcachedb.server.command.DefaultCommands;
import io.jcachedb.server.pubsub.PubSubManager;
import io.jcachedb.server.security.AuthManager;
import io.jcachedb.server.tx.TransactionCoordinator;
import io.jcachedb.server.tx.TransactionState;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dispatches incoming client commands through multi-database selection
 * ({@code CREATE DATABASE}, {@code SHOW DATABASES}, {@code USE}, {@code DROP DATABASE}),
 * {@link TransactionCoordinator}, {@link PubSubManager}, {@link CommandExecutor},
 * and records real telemetry in {@link MetricsCollector}.
 */
public class RequestDispatcher {

    private final CommandRegistry registry;
    private final DatabaseManager databaseManager;
    private final CommandExecutor defaultExecutor;
    private final TransactionCoordinator defaultTxCoordinator;
    private final ConcurrentHashMap<String, CommandExecutor> dbExecutors = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TransactionCoordinator> dbTxCoordinators = new ConcurrentHashMap<>();
    private final PubSubManager pubSubManager;
    private final MetricsCollector metrics;
    private volatile AuthManager authManager;

    /**
     * Enables mandatory authentication and RBAC enforcement for all TCP commands
     * except {@code AUTH}, {@code PING}, and {@code QUIT}.
     *
     * @param authManager configured auth manager (or {@code null} to disable)
     */
    public void setAuthManager(AuthManager authManager) {
        this.authManager = authManager;
    }

    public RequestDispatcher(StorageEngine storageEngine) {
        this(DefaultCommands.createRegistry(), new CommandContext(storageEngine), new PubSubManager(), new MetricsCollector());
    }

    public RequestDispatcher(
            CommandRegistry registry,
            CommandContext context,
            PubSubManager pubSubManager,
            MetricsCollector metrics
    ) {
        this.registry = registry;
        this.databaseManager = new DatabaseManager(context.getClock());
        this.defaultExecutor = new CommandExecutor(registry, context);
        this.defaultTxCoordinator = new TransactionCoordinator(this.defaultExecutor, context.getStorageEngine());
        this.pubSubManager = pubSubManager;
        this.metrics = metrics;
    }

    public record DispatchResult(String response, String commandName, boolean closeAfter) {
    }

    public DispatchResult dispatch(String rawLine) {
        return dispatch(rawLine, new TransactionState());
    }

    public DispatchResult dispatch(String rawLine, TransactionState txState) {
        long startNanos = System.nanoTime();

        List<String> tokens = tryTokenize(rawLine);
        if (!tokens.isEmpty()) {
            DispatchResult authCheck = tryHandleAuth(tokens, txState, startNanos);
            if (authCheck != null) {
                return authCheck;
            }
            DispatchResult dbAdmin = tryHandleDatabaseCommand(tokens, txState, startNanos);
            if (dbAdmin != null) {
                return dbAdmin;
            }
        }

        String dbName = txState.getSelectedDatabase();
        CommandExecutor activeExecutor = resolveExecutor(dbName);
        TransactionCoordinator activeTx = resolveTxCoordinator(dbName);

        CommandResult txResult = activeTx.handleIfTransaction(rawLine, txState);
        if (txResult != null) {
            boolean isErr = txResult.getKind() == CommandResult.Kind.ERROR;
            metrics.recordRequest("TX", System.nanoTime() - startNanos, isErr);
            return new DispatchResult(txResult.toTextProtocol(), "TX", false);
        }

        if (tokens.size() >= 3 && "PUBLISH".equalsIgnoreCase(tokens.getFirst())) {
            String channel = tokens.get(1);
            String payload = tokens.size() == 3 ? tokens.get(2) : String.join(" ", tokens.subList(2, tokens.size()));
            int accepted = pubSubManager.publish(channel, payload);
            metrics.recordRequest("PUBLISH", System.nanoTime() - startNanos, false);
            return new DispatchResult(String.valueOf(accepted), "PUBLISH", false);
        }

        CommandExecutor.ExecutionOutcome outcome = activeExecutor.executeLine(rawLine);
        long elapsedNanos = System.nanoTime() - startNanos;
        CommandResult result = outcome.result();
        boolean isErr = result.getKind() == CommandResult.Kind.ERROR;
        metrics.recordRequest(outcome.commandName(), elapsedNanos, isErr);

        if ("GET".equals(outcome.commandName().toUpperCase(Locale.ROOT)) && !isErr) {
            if (result.getKind() == CommandResult.Kind.NIL) {
                metrics.recordCacheMiss();
            } else {
                metrics.recordCacheHit();
            }
        }

        return new DispatchResult(result.toTextProtocol(), outcome.commandName(), result.isCloseAfter());
    }

    private DispatchResult tryHandleAuth(List<String> tokens, TransactionState txState, long startNanos) {
        AuthManager manager = this.authManager;
        String first = tokens.getFirst().toUpperCase(Locale.ROOT);
        if ("AUTH".equals(first)) {
            if (manager == null) {
                return new DispatchResult("-ERR authentication is not enabled", "AUTH", false);
            }
            if (tokens.size() != 3) {
                return new DispatchResult("-ERR wrong number of arguments for 'AUTH' command", "AUTH", false);
            }
            AuthManager.Role role = manager.authenticate(tokens.get(1), tokens.get(2).toCharArray());
            if (role == null) {
                metrics.recordRequest("AUTH", System.nanoTime() - startNanos, true);
                return new DispatchResult("-WRONGPASS invalid username-password pair or account locked", "AUTH", false);
            }
            txState.setAuthenticatedRole(role);
            metrics.recordRequest("AUTH", System.nanoTime() - startNanos, false);
            return new DispatchResult("OK", "AUTH", false);
        }
        if (manager == null) {
            return null;
        }
        if ("QUIT".equals(first) || "PING".equals(first)) {
            return null;
        }
        AuthManager.Role role = txState.getAuthenticatedRole();
        if (role == null) {
            metrics.recordRequest("NOAUTH", System.nanoTime() - startNanos, true);
            return new DispatchResult("-NOAUTH Authentication required", first, false);
        }
        if (!manager.isAuthorized(role, first)) {
            metrics.recordRequest("NOPERM", System.nanoTime() - startNanos, true);
            return new DispatchResult("-NOPERM this user has no permissions to run '" + first + "'", first, false);
        }
        return null;
    }

    private DispatchResult tryHandleDatabaseCommand(List<String> tokens, TransactionState txState, long startNanos) {
        String first = tokens.getFirst().toUpperCase(Locale.ROOT);
        try {
            if ("CREATE".equals(first) && tokens.size() == 3 && "DATABASE".equalsIgnoreCase(tokens.get(1))) {
                String name = tokens.get(2);
                DatabaseManager.ManagedDatabase db = databaseManager.createDatabase(name);
                CommandExecutor exec = new CommandExecutor(registry, new CommandContext(db.getStorageEngine()));
                String key = name.toLowerCase(Locale.ROOT);
                dbExecutors.put(key, exec);
                dbTxCoordinators.put(key, new TransactionCoordinator(exec, db.getStorageEngine()));
                metrics.recordRequest("CREATE_DATABASE", System.nanoTime() - startNanos, false);
                return new DispatchResult("OK", "CREATE_DATABASE", false);
            }
            if ("SHOW".equals(first) && tokens.size() == 2 && "DATABASES".equalsIgnoreCase(tokens.get(1))) {
                String list = String.join(" ", databaseManager.listDatabaseNames());
                metrics.recordRequest("SHOW_DATABASES", System.nanoTime() - startNanos, false);
                return new DispatchResult(list, "SHOW_DATABASES", false);
            }
            if ("USE".equals(first) && tokens.size() == 2) {
                String name = tokens.get(1);
                databaseManager.openOrThrow(name);
                txState.setSelectedDatabase(name.toLowerCase(Locale.ROOT));
                metrics.recordRequest("USE", System.nanoTime() - startNanos, false);
                return new DispatchResult("OK", "USE", false);
            }
            if ("DROP".equals(first) && tokens.size() == 3 && "DATABASE".equalsIgnoreCase(tokens.get(1))) {
                String name = tokens.get(2);
                boolean dropped = databaseManager.dropDatabase(name);
                String key = name.toLowerCase(Locale.ROOT);
                dbExecutors.remove(key);
                dbTxCoordinators.remove(key);
                if (key.equals(txState.getSelectedDatabase())) {
                    txState.setSelectedDatabase(DatabaseManager.DEFAULT_DATABASE);
                }
                metrics.recordRequest("DROP_DATABASE", System.nanoTime() - startNanos, false);
                return new DispatchResult(dropped ? "OK" : "-ERR database does not exist", "DROP_DATABASE", false);
            }
        } catch (InvalidArgumentException e) {
            metrics.recordRequest("DB_ADMIN", System.nanoTime() - startNanos, true);
            return new DispatchResult("-ERR " + e.getMessage(), "DB_ADMIN", false);
        }
        return null;
    }

    private CommandExecutor resolveExecutor(String dbName) {
        if (dbName == null || DatabaseManager.DEFAULT_DATABASE.equalsIgnoreCase(dbName)) {
            return defaultExecutor;
        }
        return dbExecutors.getOrDefault(dbName.toLowerCase(Locale.ROOT), defaultExecutor);
    }

    private TransactionCoordinator resolveTxCoordinator(String dbName) {
        if (dbName == null || DatabaseManager.DEFAULT_DATABASE.equalsIgnoreCase(dbName)) {
            return defaultTxCoordinator;
        }
        return dbTxCoordinators.getOrDefault(dbName.toLowerCase(Locale.ROOT), defaultTxCoordinator);
    }

    private static List<String> tryTokenize(String rawLine) {
        try {
            return CommandExecutor.tokenize(rawLine);
        } catch (IllegalArgumentException e) {
            return List.of();
        }
    }

    public CommandExecutor getExecutor() {
        return defaultExecutor;
    }

    public PubSubManager getPubSubManager() {
        return pubSubManager;
    }

    public MetricsCollector getMetrics() {
        return metrics;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }
}
