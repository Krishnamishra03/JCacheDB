package io.jcachedb.server.command;

import io.jcachedb.core.exception.InvalidArgumentException;
import io.jcachedb.core.storage.CacheEntry;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiFunction;

/**
 * Registers the standard Phase 3 JCacheDB command suite into a {@link CommandRegistry}.
 */
public final class DefaultCommands {

    private DefaultCommands() {
    }

    /**
     * Creates and populates a registry with all built-in Phase 3 commands.
     *
     * @return populated {@link CommandRegistry}
     */
    public static CommandRegistry createRegistry() {
        CommandRegistry registry = new CommandRegistry();

        // Connection commands
        register(registry, "PING", 0, 1, "PING [message]", "Check server responsiveness", (args, ctx) ->
                args.isEmpty() ? CommandResult.simpleString("PONG") : CommandResult.bulkString(args.getFirst()));

        register(registry, "ECHO", 1, -1, "ECHO message [message...]", "Return the given message", (args, ctx) ->
                CommandResult.bulkString(args.size() == 1 ? args.getFirst() : String.join(" ", args)));

        register(registry, "QUIT", 0, 0, "QUIT", "Close the current client connection", (args, ctx) ->
                CommandResult.simpleStringAndClose("OK"));

        // String commands
        register(registry, "SET", 2, -1, "SET key value [EX s | PX ms] [NX | XX] [KEEPTTL]", "Set the string value of a key", (args, ctx) -> {
            String key = args.get(0);
            String value = args.get(1);
            Long ttlMillis = null;
            boolean nx = false;
            boolean xx = false;
            boolean keepTtl = false;

            if (args.size() > 2) {
                for (int i = 2; i < args.size(); i++) {
                    String opt = args.get(i).toUpperCase(Locale.ROOT);
                    switch (opt) {
                        case "EX" -> {
                            if (i + 1 >= args.size()) {
                                throw new InvalidArgumentException("syntax error");
                            }
                            if (ttlMillis != null) {
                                throw new InvalidArgumentException("syntax error");
                            }
                            long seconds = CommandValidator.parseLong(args.get(++i));
                            if (seconds <= 0) {
                                throw new InvalidArgumentException("invalid expire time in 'SET' command");
                            }
                            try {
                                ttlMillis = Math.multiplyExact(seconds, 1_000L);
                            } catch (ArithmeticException e) {
                                throw new InvalidArgumentException("invalid expire time in 'SET' command");
                            }
                        }
                        case "PX" -> {
                            if (i + 1 >= args.size()) {
                                throw new InvalidArgumentException("syntax error");
                            }
                            if (ttlMillis != null) {
                                throw new InvalidArgumentException("syntax error");
                            }
                            long millis = CommandValidator.parseLong(args.get(++i));
                            if (millis <= 0) {
                                throw new InvalidArgumentException("invalid expire time in 'SET' command");
                            }
                            ttlMillis = millis;
                        }
                        case "NX" -> nx = true;
                        case "XX" -> xx = true;
                        case "KEEPTTL" -> keepTtl = true;
                        default -> throw new InvalidArgumentException("syntax error");
                    }
                }
            }

            boolean written = ctx.getStorageEngine().setWithOptions(
                    key, value.getBytes(StandardCharsets.UTF_8), ttlMillis, nx, xx, keepTtl);
            return written ? CommandResult.ok() : CommandResult.nil();
        });

        register(registry, "GET", 1, 1, "GET key", "Get the value of a key", (args, ctx) ->
                ctx.getStorageEngine().getString(args.getFirst())
                        .map(CommandResult::bulkString)
                        .orElseGet(CommandResult::nil));

        register(registry, "GETDEL", 1, 1, "GETDEL key", "Get the value of a key and delete it", (args, ctx) ->
                ctx.getStorageEngine().getAndDelete(args.getFirst())
                        .map(b -> new String(b, StandardCharsets.UTF_8))
                        .map(CommandResult::bulkString)
                        .orElseGet(CommandResult::nil));

        register(registry, "SETNX", 2, 2, "SETNX key value", "Set key only if it does not exist", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine()
                        .setIfAbsent(args.get(0), args.get(1).getBytes(StandardCharsets.UTF_8)) ? 1 : 0));

        register(registry, "GETSET", 2, 2, "GETSET key value", "Atomically set key and return old value", (args, ctx) ->
                ctx.getStorageEngine()
                        .getAndSet(args.get(0), args.get(1).getBytes(StandardCharsets.UTF_8))
                        .map(b -> new String(b, StandardCharsets.UTF_8))
                        .map(CommandResult::bulkString)
                        .orElseGet(CommandResult::nil));

        register(registry, "APPEND", 2, 2, "APPEND key value", "Append a value to a key", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine()
                        .append(args.get(0), args.get(1).getBytes(StandardCharsets.UTF_8))));

        register(registry, "STRLEN", 1, 1, "STRLEN key", "Get byte length of stored value", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine()
                        .getEntry(args.getFirst())
                        .map(CacheEntry::getValueLength)
                        .orElse(0)));

        register(registry, "INCR", 1, 1, "INCR key", "Increment integer value of key by 1", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine().incrementBy(args.getFirst(), 1L)));

        register(registry, "INCRBY", 2, 2, "INCRBY key increment", "Increment integer value of key by delta", (args, ctx) -> {
            long delta = CommandValidator.parseLong(args.get(1));
            return CommandResult.integer(ctx.getStorageEngine().incrementBy(args.get(0), delta));
        });

        register(registry, "DECR", 1, 1, "DECR key", "Decrement integer value of key by 1", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine().incrementBy(args.getFirst(), -1L)));

        register(registry, "DECRBY", 2, 2, "DECRBY key decrement", "Decrement integer value of key by delta", (args, ctx) -> {
            long delta = CommandValidator.parseLong(args.get(1));
            long negated;
            try {
                negated = Math.negateExact(delta);
            } catch (ArithmeticException e) {
                throw new InvalidArgumentException("decrement would overflow");
            }
            return CommandResult.integer(ctx.getStorageEngine().incrementBy(args.get(0), negated));
        });

        register(registry, "MGET", 1, -1, "MGET key [key...]", "Get values of multiple keys", (args, ctx) -> {
            List<CommandResult> results = new ArrayList<>(args.size());
            for (String key : args) {
                results.add(ctx.getStorageEngine().getString(key)
                        .map(CommandResult::bulkString)
                        .orElseGet(CommandResult::nil));
            }
            return CommandResult.array(results);
        });

        register(registry, "MSET", 2, -1, "MSET key value [key value...]", "Set multiple keys atomically in order", (args, ctx) -> {
            if (args.size() % 2 != 0) {
                throw new InvalidArgumentException("wrong number of arguments for 'MSET' command");
            }
            for (int i = 0; i < args.size(); i += 2) {
                ctx.getStorageEngine().set(args.get(i), args.get(i + 1));
            }
            return CommandResult.ok();
        });

        // Key management commands
        register(registry, "DEL", 1, -1, "DEL key [key...]", "Delete one or more keys", (args, ctx) -> {
            long deleted = 0;
            for (String key : args) {
                if (ctx.getStorageEngine().delete(key)) {
                    deleted++;
                }
            }
            return CommandResult.integer(deleted);
        });

        register(registry, "EXISTS", 1, -1, "EXISTS key [key...]", "Count how many keys exist", (args, ctx) -> {
            long count = 0;
            for (String key : args) {
                if (ctx.getStorageEngine().exists(key)) {
                    count++;
                }
            }
            return CommandResult.integer(count);
        });

        register(registry, "TYPE", 1, 1, "TYPE key", "Return the data type of a key", (args, ctx) -> {
            String key = args.getFirst();
            return ctx.getStorageEngine().getEntry(key)
                    .map(e -> e.getDataType().name().toLowerCase(Locale.ROOT))
                    .or(() -> ctx.getCollectionStore().getType(key).map(t -> t.name().toLowerCase(Locale.ROOT)))
                    .map(CommandResult::simpleString)
                    .orElseGet(() -> CommandResult.simpleString("none"));
        });

        register(registry, "RENAME", 2, 2, "RENAME key newkey", "Rename a key", (args, ctx) -> {
            ctx.getStorageEngine().rename(args.get(0), args.get(1));
            return CommandResult.ok();
        });

        register(registry, "EXPIRE", 2, 2, "EXPIRE key seconds", "Set a key's time to live in seconds", (args, ctx) -> {
            long seconds = CommandValidator.parseLong(args.get(1));
            long millis;
            if (seconds <= 0) {
                millis = 0L;
            } else {
                try {
                    millis = Math.multiplyExact(seconds, 1_000L);
                } catch (ArithmeticException e) {
                    throw new InvalidArgumentException("invalid expire time in 'EXPIRE' command");
                }
            }
            return CommandResult.integer(ctx.getStorageEngine().expire(args.get(0), millis) ? 1 : 0);
        });

        register(registry, "PEXPIRE", 2, 2, "PEXPIRE key milliseconds", "Set a key's time to live in milliseconds", (args, ctx) -> {
            long millis = CommandValidator.parseLong(args.get(1));
            return CommandResult.integer(ctx.getStorageEngine().expire(args.get(0), millis) ? 1 : 0);
        });

        register(registry, "TTL", 1, 1, "TTL key", "Get the remaining time to live in seconds", (args, ctx) -> {
            long pttl = ctx.getStorageEngine().ttlMillis(args.getFirst());
            if (pttl < 0) {
                return CommandResult.integer(pttl);
            }
            return CommandResult.integer((pttl + 500L) / 1_000L);
        });

        register(registry, "PTTL", 1, 1, "PTTL key", "Get the remaining time to live in milliseconds", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine().ttlMillis(args.getFirst())));

        register(registry, "PERSIST", 1, 1, "PERSIST key", "Remove the expiration from a key", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine().persist(args.getFirst()) ? 1 : 0));

        register(registry, "DBSIZE", 0, 0, "DBSIZE", "Return the number of keys in the database", (args, ctx) ->
                CommandResult.integer(ctx.getStorageEngine().size()));

        // Server commands
        register(registry, "TIME", 0, 0, "TIME", "Return current server epoch seconds and microseconds", (args, ctx) -> {
            Instant now = ctx.getClock().instant();
            return CommandResult.array(List.of(
                    CommandResult.bulkString(String.valueOf(now.getEpochSecond())),
                    CommandResult.bulkString(String.valueOf(now.getNano() / 1_000))
            ));
        });

        register(registry, "FLUSHDB", 0, 0, "FLUSHDB", "Remove all keys from the database", (args, ctx) -> {
            ctx.getStorageEngine().clear();
            ctx.getCollectionStore().clear();
            return CommandResult.ok();
        });

        register(registry, "INFO", 0, 0, "INFO", "Return basic server information", (args, ctx) -> {
            String info = "jcachedb_version:0.1.0-SNAPSHOT"
                    + " | java_version:" + System.getProperty("java.version")
                    + " | uptime_seconds:" + ctx.getUptimeSeconds()
                    + " | keys:" + ctx.getStorageEngine().size();
            return CommandResult.bulkString(info);
        });

        CollectionCommands.registerAll(registry);

        return registry;
    }

    private static void register(
            CommandRegistry registry,
            String name,
            int minArgs,
            int maxArgs,
            String usage,
            String description,
            BiFunction<List<String>, CommandContext, CommandResult> handler
    ) {
        registry.register(new SimpleCommand(name, minArgs, maxArgs, usage, description, handler));
    }

    private record SimpleCommand(
            String name,
            int minArgs,
            int maxArgs,
            String usage,
            String description,
            BiFunction<List<String>, CommandContext, CommandResult> handler
    ) implements Command {
        @Override
        public CommandResult execute(List<String> args, CommandContext context) {
            return handler.apply(args, context);
        }
    }
}
