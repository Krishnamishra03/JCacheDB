package io.jcachedb.server.tx;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.server.command.CommandContext;
import io.jcachedb.server.command.CommandExecutor;
import io.jcachedb.server.command.CommandResult;
import io.jcachedb.server.command.DefaultCommands;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionTest {

    @Test
    void shouldQueueAndExecuteTransactionAtomically() {
        InMemoryStorageEngine engine = new InMemoryStorageEngine();
        CommandExecutor executor = new CommandExecutor(DefaultCommands.createRegistry(), new CommandContext(engine));
        TransactionCoordinator coordinator = new TransactionCoordinator(executor, engine);
        TransactionState state = new TransactionState();

        assertThat(coordinator.handleIfTransaction("MULTI", state).toTextProtocol()).isEqualTo("OK");
        assertThat(coordinator.handleIfTransaction("SET a 10", state).toTextProtocol()).isEqualTo("QUEUED");
        assertThat(coordinator.handleIfTransaction("INCR a", state).toTextProtocol()).isEqualTo("QUEUED");
        assertThat(engine.exists("a")).isFalse();

        CommandResult exec = coordinator.handleIfTransaction("EXEC", state);
        assertThat(exec.getArrayValues()).hasSize(2);
        assertThat(exec.getArrayValues().get(0).toTextProtocol()).isEqualTo("OK");
        assertThat(exec.getArrayValues().get(1).toTextProtocol()).isEqualTo("11");
    }

    @Test
    void shouldAbortTransactionWhenWatchedKeyChanges() {
        InMemoryStorageEngine engine = new InMemoryStorageEngine();
        engine.set("balance", "100");
        CommandExecutor executor = new CommandExecutor(DefaultCommands.createRegistry(), new CommandContext(engine));
        TransactionCoordinator coordinator = new TransactionCoordinator(executor, engine);
        TransactionState state = new TransactionState();

        assertThat(coordinator.handleIfTransaction("WATCH balance", state).toTextProtocol()).isEqualTo("OK");
        assertThat(coordinator.handleIfTransaction("MULTI", state).toTextProtocol()).isEqualTo("OK");
        assertThat(coordinator.handleIfTransaction("SET balance 50", state).toTextProtocol()).isEqualTo("QUEUED");

        // Another client modifies watched key concurrently
        engine.set("balance", "200");

        assertThat(coordinator.handleIfTransaction("EXEC", state).toTextProtocol()).isEqualTo("NIL");
        assertThat(engine.getString("balance")).contains("200");
    }

    @Test
    void shouldDiscardQueuedCommandsCleanly() {
        InMemoryStorageEngine engine = new InMemoryStorageEngine();
        CommandExecutor executor = new CommandExecutor(DefaultCommands.createRegistry(), new CommandContext(engine));
        TransactionCoordinator coordinator = new TransactionCoordinator(executor, engine);
        TransactionState state = new TransactionState();

        coordinator.handleIfTransaction("MULTI", state);
        coordinator.handleIfTransaction("SET x 1", state);
        assertThat(coordinator.handleIfTransaction("DISCARD", state).toTextProtocol()).isEqualTo("OK");
        assertThat(coordinator.handleIfTransaction("EXEC", state).toTextProtocol()).startsWith("-ERR");
        assertThat(engine.exists("x")).isFalse();
    }
}
