package io.jcachedb.server.command;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class CommandExecutionTest {

    private CommandExecutor executor;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-28T06:00:00Z"), ZoneOffset.UTC);
        InMemoryStorageEngine engine = new InMemoryStorageEngine(clock);
        CommandContext ctx = new CommandContext(engine, clock);
        executor = new CommandExecutor(DefaultCommands.createRegistry(), ctx);
    }

    @Test
    void shouldExecuteStringAndAtomicCommands() {
        assertThat(exec("SET name Krishna")).isEqualTo("OK");
        assertThat(exec("GET name")).isEqualTo("Krishna");
        assertThat(exec("SETNX name Other")).isEqualTo("0");
        assertThat(exec("SETNX city Indore")).isEqualTo("1");
        assertThat(exec("GETSET city Bhopal")).isEqualTo("Indore");
        assertThat(exec("GET city")).isEqualTo("Bhopal");
        assertThat(exec("APPEND name \" Ji\"")).isEqualTo("10");
        assertThat(exec("GET name")).isEqualTo("Krishna Ji");
        assertThat(exec("STRLEN name")).isEqualTo("10");
        assertThat(exec("STRLEN missing")).isEqualTo("0");

        assertThat(exec("INCR counter")).isEqualTo("1");
        assertThat(exec("INCRBY counter 9")).isEqualTo("10");
        assertThat(exec("DECR counter")).isEqualTo("9");
        assertThat(exec("DECRBY counter 4")).isEqualTo("5");
        assertThat(exec("INCR name")).startsWith("-ERR");

        assertThat(exec("SET max " + Long.MAX_VALUE)).isEqualTo("OK");
        assertThat(exec("INCR max")).startsWith("-ERR");
    }

    @Test
    void shouldExecuteBulkKeyAndServerCommands() {
        assertThat(exec("MSET a 1 b 2 c 3")).isEqualTo("OK");
        assertThat(exec("MGET a b missing c")).isEqualTo("1 2 NIL 3");
        assertThat(exec("TYPE a")).isEqualTo("string");
        assertThat(exec("TYPE missing")).isEqualTo("none");
        assertThat(exec("RENAME a a_new")).isEqualTo("OK");
        assertThat(exec("EXISTS a a_new")).isEqualTo("1");
        assertThat(exec("RENAME missing x")).startsWith("-ERR");
        assertThat(exec("DBSIZE")).isEqualTo("3");
        assertThat(exec("TIME")).contains(" ");
        assertThat(exec("INFO")).contains("jcachedb_version:0.1.0-SNAPSHOT");
        assertThat(exec("FLUSHDB")).isEqualTo("OK");
        assertThat(exec("DBSIZE")).isEqualTo("0");
    }

    @Test
    void shouldHandleTtlAndSetOptionCommands() {
        assertThat(exec("SET session abc EX 60")).isEqualTo("OK");
        assertThat(exec("TTL session")).isEqualTo("60");
        assertThat(exec("PTTL session")).isEqualTo("60000");
        assertThat(exec("SET session xyz NX")).isEqualTo("NIL");
        assertThat(exec("SET session xyz XX KEEPTTL")).isEqualTo("OK");
        assertThat(exec("GET session")).isEqualTo("xyz");
        assertThat(exec("TTL session")).isEqualTo("60");
        assertThat(exec("PERSIST session")).isEqualTo("1");
        assertThat(exec("TTL session")).isEqualTo("-1");
        assertThat(exec("EXPIRE session 10")).isEqualTo("1");
        assertThat(exec("TTL session")).isEqualTo("10");
        assertThat(exec("PEXPIRE session 2500")).isEqualTo("1");
        assertThat(exec("PTTL session")).isEqualTo("2500");
        assertThat(exec("GETDEL session")).isEqualTo("xyz");
        assertThat(exec("TTL session")).isEqualTo("-2");
        assertThat(exec("SET bad val EX 0")).startsWith("-ERR");
        assertThat(exec("SET bad val NX XX")).startsWith("-ERR");
    }

    @Test
    void shouldHandleQuotesAndInvalidInputs() {
        assertThat(exec("SET greeting \"hello \\\"world\\\"\"")).isEqualTo("OK");
        assertThat(exec("GET greeting")).isEqualTo("hello \"world\"");
        assertThat(exec("SET broken \"unclosed")).startsWith("-ERR");
        assertThat(exec("   ")).startsWith("-ERR");
        assertThat(exec("GET")).startsWith("-ERR");
        assertThat(exec("MSET onlykey")).startsWith("-ERR");
        assertThat(exec("NOPE")).startsWith("-ERR unknown command");
    }

    private String exec(String line) {
        return executor.executeLine(line).result().toTextProtocol();
    }
}
