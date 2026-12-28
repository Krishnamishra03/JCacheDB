package io.jcachedb.core.storage;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThatNoException;

class CollectionStoreConcurrencyTest {

    @Test
    void shouldHandleConcurrentReadsAndWritesAcrossAllCollectionTypesWithoutRace() {
        CollectionStore store = new CollectionStore();
        int threads = 8;
        int iterations = 500;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        assertThatNoException().isThrownBy(() -> {
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int t = 0; t < threads; t++) {
                    final int id = t;
                    futures.add(executor.submit(() -> {
                        start.await();
                        for (int i = 0; i < iterations; i++) {
                            String v = id + ":" + i;
                            store.rpush("list", List.of(v));
                            store.lrange("list", 0, -1);
                            store.lpop("list");

                            store.sadd("set", List.of(v));
                            store.smembers("set");
                            store.sismember("set", v);
                            store.srem("set", List.of(v));

                            store.hset("hash", List.of(v, "val"));
                            store.hgetall("hash");
                            store.hget("hash", v);
                            store.hdel("hash", List.of(v));

                            store.zadd("zset", List.of(String.valueOf(i), v));
                            store.zrange("zset", 0, -1);
                            store.zscore("zset", v);
                            store.zrem("zset", List.of(v));
                        }
                        return null;
                    }));
                }
                start.countDown();
                for (Future<?> f : futures) {
                    f.get();
                }
            }
        });
    }
}
