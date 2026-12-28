# JCacheDB Engineering Decisions Log

## ADR-001: Multi-Module Maven Architecture
- **Context:** JCacheDB needs strict separation between the core storage engine, networking, protocol, persistence, replication, CLI, client SDK, monitoring, admin API, and dashboard.
- **Decision:** Use a Maven multi-module project (`io.jcachedb:jcachedb-parent`) with Java 21 (`--release 21`). Add each module to `<modules>` only once created so the repository stays compilable and runnable after every phase.
- **Consequences:** `jcachedb-core` has zero dependency on networking, HTTP, or Spring Boot.

## ADR-002: `ConcurrentHashMap` as Initial Storage Backing Store
- **Context:** Phase 1 requires a correct, thread-safe, average O(1) key-value store.
- **Decision:** Implement `InMemoryStorageEngine` using `java.util.concurrent.ConcurrentHashMap<String, CacheEntry>`.
- **Trade-offs:** Java's `ConcurrentHashMap` provides fine-grained bin-level locking, lock-free reads, and well-tested memory visibility guarantees under Java's memory model. It consumes slightly more memory per entry than a flat custom hash table, which can be explored and benchmarked later.

## ADR-003: Defensive Copying for Binary Safety
- **Context:** Callers may pass mutable `byte[]` values and modify them after `set()` or after `get()`.
- **Decision:** `CacheEntry` defensively copies the byte array in both its constructor and `getValue()`.
- **Trade-offs:** Eliminates silent data corruption at the cost of a small array copy on write/read.

## ADR-004: Injectable `Clock` & Monotonic Entry Versions
- **Context:** Future TTL expiration, optimistic transactions (`WATCH`/`EXEC`), and deterministic unit tests require controllable time and write versioning.
- **Decision:** Pass `java.time.Clock` into `InMemoryStorageEngine` and assign every write a strictly increasing `version` via `AtomicLong`.
- **Trade-offs:** Minimal overhead now, prevents flaky `Thread.sleep`-based tests and stale-expiration bugs in later phases.

## ADR-005: Thread-Safe Metadata Updates in `CacheEntry`
- **Context:** `lastAccessAtMillis` and `accessFrequency` are updated on every `GET`.
- **Decision:** Store them in `AtomicLong` fields inside `CacheEntry` (`accumulateAndGet(now, Math::max)` and `incrementAndGet()`).
- **Trade-offs:** Avoids allocating a brand-new `CacheEntry` object on every read while preserving thread safety.
