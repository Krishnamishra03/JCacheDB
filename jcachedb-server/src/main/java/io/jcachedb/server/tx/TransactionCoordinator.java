package io.jcachedb.server.tx;

import io.jcachedb.core.storage.StorageEngine;
import io.jcachedb.server.command.CommandExecutor;
import io.jcachedb.server.command.CommandResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Coordinates Redis-style optimistic transactions ({@code MULTI}, {@code EXEC},
 * {@code DISCARD}, {@code WATCH}, {@code UNWATCH}) without interleaving queued writes.
 *
 * <p>Note: Runtime errors inside an individual queued command do NOT roll back earlier
 * commands in the same {@code EXEC} batch (matching Redis semantics).
 */
public final class TransactionCoordinator {

    private final CommandExecutor executor;
    private final StorageEngine storageEngine;
    private final ReentrantLock execLock = new ReentrantLock();

    public TransactionCoordinator(CommandExecutor executor, StorageEngine storageEngine) {
        this.executor = executor;
        this.storageEngine = storageEngine;
    }

    /**
     * Intercepts transaction control commands or queues commands while inside {@code MULTI}.
     *
     * @param rawLine incoming client command line
     * @param state   per-client transaction state
     * @return {@link CommandResult} if handled as part of a transaction, or {@code null} to execute normally
     */
    public CommandResult handleIfTransaction(String rawLine, TransactionState state) {
        List<String> tokens;
        try {
            tokens = CommandExecutor.tokenize(rawLine);
        } catch (IllegalArgumentException e) {
            return state.isInMulti() ? CommandResult.error(e.getMessage()) : null;
        }
        if (tokens.isEmpty()) {
            return null;
        }
        String cmd = tokens.getFirst().toUpperCase(Locale.ROOT);

        return switch (cmd) {
            case "MULTI" -> {
                if (state.isInMulti()) {
                    yield CommandResult.error("MULTI calls can not be nested");
                }
                state.begin();
                yield CommandResult.ok();
            }
            case "DISCARD" -> {
                if (!state.isInMulti()) {
                    yield CommandResult.error("DISCARD without MULTI");
                }
                state.discard();
                yield CommandResult.ok();
            }
            case "WATCH" -> {
                if (state.isInMulti()) {
                    yield CommandResult.error("WATCH inside MULTI is not allowed");
                }
                if (tokens.size() < 2) {
                    yield CommandResult.error("wrong number of arguments for 'WATCH' command");
                }
                for (int i = 1; i < tokens.size(); i++) {
                    state.watch(tokens.get(i), storageEngine);
                }
                yield CommandResult.ok();
            }
            case "UNWATCH" -> {
                state.unwatchAll();
                yield CommandResult.ok();
            }
            case "EXEC" -> executeTransaction(state);
            default -> {
                if (state.isInMulti()) {
                    state.queue(rawLine);
                    yield CommandResult.simpleString("QUEUED");
                }
                yield null;
            }
        };
    }

    private CommandResult executeTransaction(TransactionState state) {
        if (!state.isInMulti()) {
            return CommandResult.error("EXEC without MULTI");
        }
        List<String> queued = state.drainQueue();
        execLock.lock();
        try {
            if (state.hasWatchedConflict(storageEngine)) {
                state.unwatchAll();
                return CommandResult.nil();
            }
            List<CommandResult> results = new ArrayList<>(queued.size());
            for (String line : queued) {
                results.add(executor.executeLine(line).result());
            }
            state.unwatchAll();
            return CommandResult.array(results);
        } finally {
            execLock.unlock();
        }
    }
}
