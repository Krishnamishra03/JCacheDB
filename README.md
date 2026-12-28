# JCacheDB

> **Your Database. Your Machine. Your Control.**  
> An offline-first, self-hosted, Redis-inspired in-memory key-value database engine built from scratch in **Java 21**.

**Live Product Website:** https://jcachedb-engine.netlify.app  
**Repository:** https://github.com/Krishnamishra03/JCacheDB

---

## Key Features

### Core Storage Engine (`jcachedb-core`)
- **Custom In-Memory Engine** backed by `ConcurrentHashMap` with average `O(1)` `GET`/`SET`/`DEL`/`EXISTS`
- **Binary-Safe Values** with defensive byte-array copying on write & read (prevents external mutation)
- **Rich Entry Metadata:** data type, creation timestamp, last access timestamp, expiration timestamp, access frequency, estimated memory bytes, and monotonic entry version
- **Atomic Operations:** `SETNX`, `GETSET`, `APPEND`, `INCR`/`DECR`/`INCRBY`/`DECRBY` (overflow-safe via `Math.addExact`), deadlock-free `RENAME`
- **Data Structures (`CollectionStore`):**
  - **Lists:** `LPUSH`, `RPUSH`, `LPOP`, `RPOP`, `LLEN`, `LRANGE`
  - **Sets:** `SADD`, `SREM`, `SMEMBERS`, `SISMEMBER`, `SCARD`, `SUNION`, `SINTER`
  - **Hashes:** `HSET`, `HGET`, `HDEL`, `HGETALL`, `HEXISTS`, `HLEN`, `HINCRBY`
  - **Sorted Sets:** `ZADD`, `ZREM`, `ZRANGE`, `ZSCORE`, `ZRANK`, `ZCARD` (ordered by score + member)
- **Multi-Database Isolation (`DatabaseManager`):** independent key namespaces (`CREATE DATABASE`, `SHOW DATABASES`, `USE`, `DROP DATABASE`) with directory-traversal validation

### Automatic TTL & Expiration (`ExpirationManager`)
- **Lazy Expiration** on read/check/delete — expired keys are never returned
- **Active Background Expiration** via min-heap (`PriorityQueue`) — avoids full keyspace scans
- **Version-Checked Events** prevent stale expiration events from deleting overwritten/persisted values
- **Injectable `Clock`** for deterministic unit testing
- Commands: `SET EX/PX/NX/XX/KEEPTTL`, `EXPIRE`, `PEXPIRE`, `TTL`, `PTTL`, `PERSIST`, `GETDEL`

### Cache Eviction & Memory Management
- **Manual O(1) LRU** (`HashMap` + custom Doubly Linked List with sentinels)
- **Manual O(1) LFU** (frequency map + `LinkedHashSet` buckets + `minFrequency` tracker)
- **O(1) Random** (`ArrayList` + index map with swap-with-last removal)
- **Volatile TTL** (`TreeSet` ordered by earliest expiry)
- **No Eviction**
- `MemoryManager` separates estimated entry memory from actual JVM heap consumption

### Networking & Protocol (`jcachedb-server`, `jcachedb-protocol`)
- **Java 21 Virtual Threads TCP Server** (default `127.0.0.1:7379`, backlog `1024`, connection limits, idle timeout, oversized request protection)
- Handles fragmented TCP reads, pipelining, and concurrent bursts
- **Binary-Safe RESP2 Protocol Codec** supporting all 7 data types (`+`, `-`, `:`, `$`, `$-1`, `*`, `*-1`), inline fallback, and max bulk/array/line/nesting limits
- **Command Pattern + `CommandRegistry`** (50+ commands, no giant switch-case)

### Persistence, Recovery & Backups (`jcachedb-persistence`)
- **Versioned Binary Snapshots (`JCDB` v1)** with trailing **CRC32**, `fsync`, and atomic temp-file replacement (zero unsafe Java native deserialization)
- **Append Only File (AOF)** with configurable fsync policies: `ALWAYS`, `EVERY_SECOND`, `NO`
- **Log Compaction (`AOFRewriter`)** & checkpoint-aware **`RecoveryManager`** with torn-tail detection
- **Compressed Backups (`BackupManager`):** GZIP `.jdbbackup` creation, integrity verification, and restore

### Transactions, Pub/Sub & Replication
- **Optimistic Transactions (`TransactionCoordinator`):** `MULTI`, `EXEC`, `DISCARD`, `WATCH`, `UNWATCH` using entry versions
- **Pub/Sub (`PubSubManager`):** multi-channel fan-out, bounded subscriber queues (slow-client protection), auto-cleanup on disconnect, live `PUBLISH` over TCP
- **Replication (`jcachedb-replication`):** bounded circular `ReplicationBacklog`, offsets, incremental catch-up vs full-sync fallback, replica lag, heartbeats, read-only replica role

### Security & Monitoring (`jcachedb-monitoring`)
- **`AuthManager`:** salted `PBKDF2WithHmacSHA256` (120,000 iterations), constant-time comparison, RBAC (`ADMIN`, `READ_WRITE`, `READ_ONLY`), brute-force lockout (5 attempts), bounded failed-attempt tracking (`10,000` max), `AUTH [REDACTED]` log masking
- **Live TCP Auth & RBAC Enforcement:** `-NOAUTH`, `-WRONGPASS`, `-NOPERM` verified over real TCP
- **`MetricsCollector`:** lock-free `LongAdder` counters, hit/miss ratio, rolling **Avg / P50 / P95 / P99** latency, **Prometheus** exposition format

### Execution Modes, SDKs & Tools
- **Embedded Mode (`jcachedb-embedded`):** `JCacheDB.open("./dir")` with exclusive OS `FileChannel.tryLock()` + auto-persistence, or `JCacheDB.inMemory()`
- **Interactive CLI (`jcachedb-cli`):** colors, round-trip timing, script mode (`-e`), password-safe history
- **Java Client SDK (`jcachedb-client`):** bounded connection pool, sync + `CompletableFuture` async API, CR/LF injection protection
- **Python SDK (`clients/python/jcachedb.py`):** zero-dependency, live TCP tested
- **Node.js SDK (`clients/nodejs/jcachedb.js`):** zero-dependency, live TCP tested
- **Native Desktop Controller (`jcachedb-desktop`):** Start/Stop/Restart server, Open Dashboard, System Tray, plus real Windows `jpackage` app-image build (`scripts/package-windows.ps1`)
- **Admin REST API (`jcachedb-admin-api`):** `/api/v1/health`, `/api/v1/stats`, `/api/v1/commands/execute` (`64 KB` cap, `QUIT` blocked, CORS)
- **React Admin Dashboard (`jcachedb-dashboard`):** dark theme, live stats, interactive command terminal with destructive confirmation (zero mock data)
- **Interactive Website (`jcachedb-website`):** Next.js + Tailwind + Framer Motion + Recharts (hosted on Netlify)

---

## Verified Build, Test & Benchmark Results

- **Maven Reactor (`12` modules):** **`BUILD SUCCESS`**
- **Automated Java Tests:** **`68 / 68` passing** (0 failures, 0 errors), including the mandatory **`3 × (100 concurrent TCP clients × 1,000 INCR counter = exact 100000)`** test and **`10,001`-record** embedded persistence restart test
- **Python & Node.js SDKs:** live TCP integration tests **PASS**
- **React Dashboard:** `tsc && vite build` **PASS** (`1.71 s`)
- **Next.js Website:** `next build` static export **PASS**
- **Real Local Benchmark (`BenchmarkRunner 100000 128`, Windows 11 amd64, Java `21.0.12.1`, 16 CPUs):**
  - `SET`: **`1,789,889 ops/sec`** (`p50=0.20 µs`, `p95=0.50 µs`, `p99=0.80 µs`)
  - `GET`: **`4,282,509 ops/sec`** (`p50=0.10 µs`, `p95=0.40 µs`, `p99=0.60 µs`)

---

## Quick Start

### Build & Run All Tests
```bash
mvn clean test
```

### Embedded Java Usage
```java
try (JCacheDB db = JCacheDB.open("./myapp")) {
    db.set("name", "Alex");
    String name = db.get("name");
    db.setEx("otp", 60, "458921");
}
```

### Java Client SDK Usage
```java
try (JCacheClient client = new JCacheClient("127.0.0.1", 7379)) {
    client.set("username", "Alex");
    String name = client.get("username");
    client.setEx("session", 60, "active");
    long count = client.increment("counter");
}
```

### Docker Compose
```bash
docker compose up --build
```

---

## Documentation
- [docs/architecture.md](docs/architecture.md) — Mermaid architecture & request/recovery diagrams
- [docs/concurrency.md](docs/concurrency.md) — lock ordering & concurrency model
- [docs/engineering-review.md](docs/engineering-review.md) — Principal Engineer review findings & fixes
- [docs/lan-server.md](docs/lan-server.md) — LAN mode, Auth, TLS & firewall checklist
- [PROGRESS.md](PROGRESS.md) & [DECISIONS.md](DECISIONS.md)

---

## Known Limitations
- **Not yet ready for public internet production:** `SSLServerSocket` TLS transport wrapper and signed `.msi`/`.deb`/`.dmg` installers (WiX/platform build hosts) remain future work.
- **Replication:** asynchronous only (no automatic failover / leader election yet).
- **SDK publishing:** Java/Python/Node.js SDKs are built locally in this repo (not published to Maven Central, PyPI, or npm yet).
