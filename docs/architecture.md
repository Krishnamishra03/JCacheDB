# JCacheDB System Architecture

## 1. High-Level Module Architecture

```mermaid
flowchart TB
    CLI["jcachedb-cli (Interactive REPL)"] -->|TCP| Server
    SDK["jcachedb-client (Pooled Java SDK)"] -->|TCP| Server
    RedisCLI["RESP2 Clients / redis-cli"] -.->|RESP2| Protocol

    subgraph Server["jcachedb-server (Virtual Threads TCP Server)"]
        Accept["TCPServer + ConnectionManager"] --> Handler["ClientHandler"]
        Handler --> Tx["TransactionCoordinator (MULTI/EXEC/WATCH)"]
        Handler --> Exec["CommandExecutor + CommandRegistry"]
        Handler --> PubSub["PubSubManager"]
        Handler --> Auth["AuthManager (PBKDF2 + RBAC)"]
    end

    Protocol["jcachedb-protocol (RESP2 Codec)"] --> Server
    Exec --> Core["jcachedb-core (Storage, TTL, Eviction, Collections)"]
    Core --> Persistence["jcachedb-persistence (Binary Snapshot + AOF + CRC32)"]
    Core --> Replication["jcachedb-replication (Backlog + Offsets + Heartbeats)"]
    Server --> Monitoring["jcachedb-monitoring (P50/P95/P99 + Prometheus)"]
```

## 2. SET / GET Request Lifecycle

```mermaid
sequenceDiagram
    participant C as Client
    participant T as TCPServer (Virtual Thread)
    participant E as CommandExecutor
    participant S as InMemoryStorageEngine
    participant X as ExpirationManager

    C->>T: SET session abc EX 60\r\n
    T->>E: executeLine(...)
    E->>S: setWithOptions("session", "abc", 60000ms)
    S->>X: schedule("session", version, expiresAt)
    S-->>E: true
    E-->>T: CommandResult.ok()
    T-->>C: OK\r\n
```

## 3. Crash Recovery Sequence

```mermaid
flowchart LR
    Start["Server Startup"] --> Snap["Load Binary Snapshot (Verify Magic + CRC32)"]
    Snap --> CP["Read checkpointSequence"]
    CP --> AOF["Replay AOF Records where seq > checkpointSequence"]
    AOF --> Tail["Stop safely on torn/corrupted trailing CRC32"]
    Tail --> Ready["Serve Live Traffic"]
```
