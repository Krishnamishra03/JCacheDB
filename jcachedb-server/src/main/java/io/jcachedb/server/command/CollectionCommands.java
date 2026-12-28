package io.jcachedb.server.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.BiFunction;

/**
 * Registers all Phase 8 collection commands: Lists, Sets, Hashes, and Sorted Sets.
 */
final class CollectionCommands {

    private CollectionCommands() {
    }

    static void registerAll(CommandRegistry registry) {
        // List commands
        reg(registry, "LPUSH", 2, -1, "LPUSH key value [value...]", "Prepend values to a list", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().lpush(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "RPUSH", 2, -1, "RPUSH key value [value...]", "Append values to a list", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().rpush(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "LPOP", 1, 1, "LPOP key", "Remove and return the first element of a list", (args, ctx) ->
                ctx.getCollectionStore().lpop(args.getFirst()).map(CommandResult::bulkString).orElseGet(CommandResult::nil));
        reg(registry, "RPOP", 1, 1, "RPOP key", "Remove and return the last element of a list", (args, ctx) ->
                ctx.getCollectionStore().rpop(args.getFirst()).map(CommandResult::bulkString).orElseGet(CommandResult::nil));
        reg(registry, "LLEN", 1, 1, "LLEN key", "Get the length of a list", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().llen(args.getFirst())));
        reg(registry, "LRANGE", 3, 3, "LRANGE key start stop", "Get a range of elements from a list", (args, ctx) -> {
            int start = (int) CommandValidator.parseLong(args.get(1));
            int stop = (int) CommandValidator.parseLong(args.get(2));
            return toBulkArray(ctx.getCollectionStore().lrange(args.get(0), start, stop));
        });

        // Set commands
        reg(registry, "SADD", 2, -1, "SADD key member [member...]", "Add members to a set", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().sadd(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "SREM", 2, -1, "SREM key member [member...]", "Remove members from a set", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().srem(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "SMEMBERS", 1, 1, "SMEMBERS key", "Get all members in a set", (args, ctx) ->
                toBulkArray(new ArrayList<>(ctx.getCollectionStore().smembers(args.getFirst()))));
        reg(registry, "SISMEMBER", 2, 2, "SISMEMBER key member", "Check if a value is a member of a set", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().sismember(args.get(0), args.get(1)) ? 1 : 0));
        reg(registry, "SCARD", 1, 1, "SCARD key", "Get the number of members in a set", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().scard(args.getFirst())));
        reg(registry, "SUNION", 1, -1, "SUNION key [key...]", "Add multiple sets", (args, ctx) ->
                toBulkArray(new ArrayList<>(ctx.getCollectionStore().sunion(args))));
        reg(registry, "SINTER", 1, -1, "SINTER key [key...]", "Intersect multiple sets", (args, ctx) ->
                toBulkArray(new ArrayList<>(ctx.getCollectionStore().sinter(args))));

        // Hash commands
        reg(registry, "HSET", 3, -1, "HSET key field value [field value...]", "Set fields in a hash", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().hset(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "HGET", 2, 2, "HGET key field", "Get the value of a hash field", (args, ctx) ->
                ctx.getCollectionStore().hget(args.get(0), args.get(1)).map(CommandResult::bulkString).orElseGet(CommandResult::nil));
        reg(registry, "HDEL", 2, -1, "HDEL key field [field...]", "Delete fields from a hash", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().hdel(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "HGETALL", 1, 1, "HGETALL key", "Get all fields and values in a hash", (args, ctx) -> {
            Map<String, String> map = ctx.getCollectionStore().hgetall(args.getFirst());
            List<CommandResult> items = new ArrayList<>(map.size() * 2);
            for (Map.Entry<String, String> e : map.entrySet()) {
                items.add(CommandResult.bulkString(e.getKey()));
                items.add(CommandResult.bulkString(e.getValue()));
            }
            return CommandResult.array(items);
        });
        reg(registry, "HEXISTS", 2, 2, "HEXISTS key field", "Check if a hash field exists", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().hexists(args.get(0), args.get(1)) ? 1 : 0));
        reg(registry, "HLEN", 1, 1, "HLEN key", "Get the number of fields in a hash", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().hlen(args.getFirst())));
        reg(registry, "HINCRBY", 3, 3, "HINCRBY key field increment", "Increment the integer value of a hash field", (args, ctx) -> {
            long delta = CommandValidator.parseLong(args.get(2));
            return CommandResult.integer(ctx.getCollectionStore().hincrby(args.get(0), args.get(1), delta));
        });

        // Sorted Set commands
        reg(registry, "ZADD", 3, -1, "ZADD key score member [score member...]", "Add members to a sorted set", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().zadd(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "ZREM", 2, -1, "ZREM key member [member...]", "Remove members from a sorted set", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().zrem(args.getFirst(), args.subList(1, args.size()))));
        reg(registry, "ZRANGE", 3, 3, "ZRANGE key start stop", "Return a range of members in a sorted set", (args, ctx) -> {
            int start = (int) CommandValidator.parseLong(args.get(1));
            int stop = (int) CommandValidator.parseLong(args.get(2));
            return toBulkArray(ctx.getCollectionStore().zrange(args.get(0), start, stop));
        });
        reg(registry, "ZSCORE", 2, 2, "ZSCORE key member", "Get the score of a sorted set member", (args, ctx) -> {
            OptionalDouble score = ctx.getCollectionStore().zscore(args.get(0), args.get(1));
            return score.isPresent() ? CommandResult.bulkString(formatScore(score.getAsDouble())) : CommandResult.nil();
        });
        reg(registry, "ZRANK", 2, 2, "ZRANK key member", "Get the index of a member in a sorted set", (args, ctx) -> {
            OptionalInt rank = ctx.getCollectionStore().zrank(args.get(0), args.get(1));
            return rank.isPresent() ? CommandResult.integer(rank.getAsInt()) : CommandResult.nil();
        });
        reg(registry, "ZCARD", 1, 1, "ZCARD key", "Get the number of members in a sorted set", (args, ctx) ->
                CommandResult.integer(ctx.getCollectionStore().zcard(args.getFirst())));
    }

    private static CommandResult toBulkArray(List<String> values) {
        return CommandResult.array(values.stream().map(CommandResult::bulkString).toList());
    }

    private static String formatScore(double score) {
        if (score == Math.rint(score) && !Double.isInfinite(score)) {
            return Long.toString((long) score);
        }
        return Double.toString(score);
    }

    private static void reg(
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
