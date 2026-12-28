# JCacheDB

> **A High-Performance Distributed In-Memory Key-Value Database Built From Scratch in Java 21.**

JCacheDB is a Redis-inspired, multi-module standalone database engine built from scratch using Java 21 LTS, Virtual Threads, Maven, and standard Java libraries — with **zero** external database, caching, or Spring Boot dependencies inside the core engine.

## Modules (8 Maven Modules)

| Module | Responsibility |
| --- | --- |
| `jcachedb-core` | `ConcurrentHashMap` storage engine, binary-safe `CacheEntry`, lazy + min-heap TTL (`ExpirationManager`), manual O(1) `LRU`/`LFU`/`Random`/`VolatileTTL`/`NoEviction`, `MemoryManager`, and `CollectionStore` (`LIST`, `SET`, `HASH`, `ZSET`) |
| `jcachedb-protocol` | Binary-safe RESP2 encoder/decoder for all 7 data types, defensive limits, inline fallback |
| `jcachedb-persistence` | Versioned binary snapshots (`JCDB` v1 + CRC32 + atomic rename), AOF (`ALWAYS`/`EVERY_SECOND`/`NO` fsync), log compaction, and `RecoveryManager` |
| `jcachedb-replication` | Bounded circular `ReplicationBacklog`, offsets, incremental vs full-sync fallback, lag & heartbeat tracking |
| `jcachedb-monitoring` | Lock-free `LongAdder` counters, hit/miss ratio, rolling P50/P95/P99 latency, Prometheus text exporter |
| `jcachedb-server` | Virtual-thread TCP server (backlog `1024`, connection limits, idle timeouts), Command Pattern + `CommandRegistry`, `TransactionCoordinator`, `PubSubManager`, `AuthManager` (PBKDF2 + RBAC) |
| `jcachedb-client` | Pooled Java client SDK (`JCacheClient`) with sync + `CompletableFuture` async methods |
| `jcachedb-cli` | Interactive REPL client (`jcachedb-cli`) with colors, timing, script mode, and password-safe history |

## Supported Commands

- **Connection:** `PING`, `ECHO`, `QUIT`
- **Strings:** `SET` (`EX`, `PX`, `NX`, `XX`, `KEEPTTL`), `GET`, `GETDEL`, `SETNX`, `GETSET`, `APPEND`, `STRLEN`, `INCR`, `INCRBY`, `DECR`, `DECRBY`, `MGET`, `MSET`
- **Keys:** `DEL`, `EXISTS`, `EXPIRE`, `PEXPIRE`, `TTL`, `PTTL`, `PERSIST`, `TYPE`, `RENAME`, `DBSIZE`
- **Lists:** `LPUSH`, `RPUSH`, `LPOP`, `RPOP`, `LLEN`, `LRANGE`
- **Sets:** `SADD`, `SREM`, `SMEMBERS`, `SISMEMBER`, `SCARD`, `SUNION`, `SINTER`
- **Hashes:** `HSET`, `HGET`, `HDEL`, `HGETALL`, `HEXISTS`, `HLEN`, `HINCRBY`
- **Sorted Sets:** `ZADD`, `ZREM`, `ZRANGE`, `ZSCORE`, `ZRANK`, `ZCARD`
- **Transactions (via `TransactionCoordinator`):** `MULTI`, `EXEC`, `DISCARD`, `WATCH`, `UNWATCH`
- **Server:** `TIME`, `FLUSHDB`, `INFO`

## Architecture

See [docs/architecture.md](docs/architecture.md) and [docs/concurrency.md](docs/concurrency.md) for Mermaid diagrams and lock-ordering details.

## Quick Start

### Build & Run All Tests

```bash
mvn clean package
```

**Latest Verified Build Result:** `BUILD SUCCESS` — **57 / 57 automated tests passing** across all 8 modules (including the mandatory `3 × (100 concurrent TCP clients × 1,000 INCR counter = exact 100000)` test).

### Run Server

```powershell
java -cp "jcachedb-server/target/jcachedb-server-0.1.0-SNAPSHOT.jar;jcachedb-core/target/jcachedb-core-0.1.0-SNAPSHOT.jar;C:\Users\krish\.m2\repository\org\slf4j\slf4j-api\2.0.18\slf4j-api-2.0.18.jar;C:\Users\krish\.m2\repository\ch\qos\logback\logback-classic\1.5.34\logback-classic-1.5.34.jar;C:\Users\krish\.m2\repository\ch\qos\logback\logback-core\1.5.34\logback-core-1.5.34.jar" io.jcachedb.server.ServerMain
```

### Run CLI

```powershell
java -jar jcachedb-cli/target/jcachedb-cli-0.1.0-SNAPSHOT.jar -h 127.0.0.1 -p 7379
```

### Java SDK Example

```java
try (JCacheClient client = new JCacheClient("localhost", 7379)) {
    client.set("username", "Krishna");
    String name = client.get("username");
    client.setEx("session", 60, "active");
    long count = client.increment("counter");
    client.delete("username");
}
```

### Docker Compose

```bash
docker compose up --build
```

## Known Limitations & Remaining Roadmap

- **Not yet scaffolded:** `jcachedb-admin-api` (Spring Boot REST/SSE), `jcachedb-dashboard` (React/Vite/Tailwind), and `jcachedb-benchmarks` (JMH).
- **Replication:** Asynchronous only; automatic failover / leader election is intentionally excluded until a split-brain-safe consensus design exists.
- **No fabricated benchmarks:** Run real measurements before citing throughput/latency claims.

See [PROGRESS.md](PROGRESS.md) and [DECISIONS.md](DECISIONS.md) for full phase tracking and engineering decisions.
