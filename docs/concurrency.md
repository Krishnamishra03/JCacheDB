# JCacheDB Concurrency Design

## 1. Concurrency Model

JCacheDB uses a **shared-memory, fine-grained concurrency model** paired with **Java 21 Virtual Threads**:

- **Network Layer:** One virtual thread per client connection (`Executors.newVirtualThreadPerTaskExecutor()`).
- **Storage Layer:** `ConcurrentHashMap<String, CacheEntry>` provides lock-free reads and per-bin write locking.
- **Metadata Layer:** `CacheEntry` uses `AtomicLong` for `lastAccessAtMillis` and `accessFrequency`.
- **Versioning:** `AtomicLong versionSequence` assigns every mutation a strictly increasing version number.
- **Expiration:** `ExpirationManager` protects its `PriorityQueue` min-heap with a dedicated `ReentrantLock` and validates `entry.version == expectedVersion` inside `ConcurrentHashMap.computeIfPresent(...)`.
- **Eviction:** Each `EvictionPolicy` guards its internal index (`HashMap` + doubly linked list / frequency buckets / `TreeSet`) with its own `ReentrantLock`.
- **Rename Coordination:** `InMemoryStorageEngine.rename(...)` acquires `renameLock` instead of nesting `ConcurrentHashMap.compute()` calls (which can throw `IllegalStateException: Recursive update` on hash bucket collisions).

## 2. Lock Ordering Strategy (Deadlock Prevention)

To guarantee deadlock freedom, locks are **always** acquired in this strict partial order:

```mermaid
flowchart LR
    L1["1. renameLock"] --> L2["2. ConcurrentHashMap bin lock"]
    L2 --> L3["3. ExpirationManager.heapLock"]
    L2 --> L4["4. EvictionPolicy.lock"]
```

No code holding `ExpirationManager.heapLock` or `EvictionPolicy.lock` ever acquires `renameLock` or invokes back into `ConcurrentHashMap`.

## 3. Mandatory Atomic Verification Scenario

- **Initial state:** `counter = 0`
- **Load:** 100 concurrent TCP clients, each executing `INCR counter` 1,000 times
- **Invariant:** Final value of `counter` must be **exactly `100000`** with zero lost updates
- **Mechanism:** `InMemoryStorageEngine.incrementBy(...)` performs parse + `Math.addExact` + version bump + write inside a single atomic `ConcurrentHashMap.compute()` lambda.
