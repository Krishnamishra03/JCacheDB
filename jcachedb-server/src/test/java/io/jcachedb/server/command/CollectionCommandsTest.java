package io.jcachedb.server.command;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CollectionCommandsTest {

    private CommandExecutor executor;

    @BeforeEach
    void setUp() {
        InMemoryStorageEngine engine = new InMemoryStorageEngine();
        executor = new CommandExecutor(DefaultCommands.createRegistry(), new CommandContext(engine));
    }

    @Test
    void shouldExecuteListCommands() {
        assertThat(exec("RPUSH queue a b")).isEqualTo("2");
        assertThat(exec("LPUSH queue z")).isEqualTo("3");
        assertThat(exec("LLEN queue")).isEqualTo("3");
        assertThat(exec("LRANGE queue 0 -1")).isEqualTo("z a b");
        assertThat(exec("TYPE queue")).isEqualTo("list");
        assertThat(exec("LPOP queue")).isEqualTo("z");
        assertThat(exec("RPOP queue")).isEqualTo("b");
        assertThat(exec("LRANGE queue 0 -1")).isEqualTo("a");
    }

    @Test
    void shouldExecuteSetCommands() {
        assertThat(exec("SADD s1 a b c b")).isEqualTo("3");
        assertThat(exec("SADD s2 b c d")).isEqualTo("3");
        assertThat(exec("SCARD s1")).isEqualTo("3");
        assertThat(exec("SISMEMBER s1 a")).isEqualTo("1");
        assertThat(exec("SISMEMBER s1 x")).isEqualTo("0");
        assertThat(exec("SUNION s1 s2")).isEqualTo("a b c d");
        assertThat(exec("SINTER s1 s2")).isEqualTo("b c");
        assertThat(exec("SREM s1 a")).isEqualTo("1");
        assertThat(exec("SMEMBERS s1")).isEqualTo("b c");
        assertThat(exec("TYPE s1")).isEqualTo("set");
    }

    @Test
    void shouldExecuteHashCommands() {
        assertThat(exec("HSET user name Krishna age 21")).isEqualTo("2");
        assertThat(exec("HGET user name")).isEqualTo("Krishna");
        assertThat(exec("HEXISTS user age")).isEqualTo("1");
        assertThat(exec("HLEN user")).isEqualTo("2");
        assertThat(exec("HINCRBY user age 1")).isEqualTo("22");
        assertThat(exec("HGETALL user")).isEqualTo("name Krishna age 22");
        assertThat(exec("HDEL user name")).isEqualTo("1");
        assertThat(exec("HGET user name")).isEqualTo("NIL");
        assertThat(exec("TYPE user")).isEqualTo("hash");
    }

    @Test
    void shouldExecuteSortedSetCommands() {
        assertThat(exec("ZADD lb 100 alice 250 bob 150 charlie")).isEqualTo("3");
        assertThat(exec("ZCARD lb")).isEqualTo("3");
        assertThat(exec("ZRANGE lb 0 -1")).isEqualTo("alice charlie bob");
        assertThat(exec("ZSCORE lb charlie")).isEqualTo("150");
        assertThat(exec("ZRANK lb bob")).isEqualTo("2");
        assertThat(exec("ZREM lb charlie")).isEqualTo("1");
        assertThat(exec("ZRANK lb bob")).isEqualTo("1");
        assertThat(exec("ZSCORE lb charlie")).isEqualTo("NIL");
        assertThat(exec("TYPE lb")).isEqualTo("zset");
    }

    private String exec(String line) {
        return executor.executeLine(line).result().toTextProtocol();
    }
}
