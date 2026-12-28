package io.jcachedb.core.storage;

import io.jcachedb.core.exception.InvalidArgumentException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe in-memory store for Redis-style collection data types:
 * {@link DataType#LIST}, {@link DataType#SET}, {@link DataType#HASH}, and {@link DataType#ZSET}.
 */
public final class CollectionStore {

    private final ConcurrentHashMap<String, List<String>> lists = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Set<String>> sets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Map<String, String>> hashes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, SortedSetData> zsets = new ConcurrentHashMap<>();

    private record ZEntry(double score, String member) {
    }

    private static final class SortedSetData {
        final Map<String, Double> scores = new HashMap<>();
        final TreeSet<ZEntry> ordered = new TreeSet<>(
                Comparator.comparingDouble(ZEntry::score).thenComparing(ZEntry::member)
        );

        boolean add(String member, double score) {
            Double prev = scores.put(member, score);
            if (prev != null) {
                ordered.remove(new ZEntry(prev, member));
                ordered.add(new ZEntry(score, member));
                return false;
            }
            ordered.add(new ZEntry(score, member));
            return true;
        }

        boolean remove(String member) {
            Double prev = scores.remove(member);
            if (prev == null) {
                return false;
            }
            ordered.remove(new ZEntry(prev, member));
            return true;
        }

        int size() {
            return scores.size();
        }

        List<String> range(int start, int stop) {
            List<ZEntry> snapshot = new ArrayList<>(ordered);
            return slice(snapshot.stream().map(ZEntry::member).toList(), start, stop);
        }

        OptionalDouble score(String member) {
            Double s = scores.get(member);
            return s == null ? OptionalDouble.empty() : OptionalDouble.of(s);
        }

        OptionalInt rank(String member) {
            Double s = scores.get(member);
            if (s == null) {
                return OptionalInt.empty();
            }
            int idx = 0;
            for (ZEntry entry : ordered) {
                if (entry.member().equals(member)) {
                    return OptionalInt.of(idx);
                }
                idx++;
            }
            return OptionalInt.empty();
        }
    }

    // ---- LISTS ----

    public int lpush(String key, List<String> values) {
        AtomicInteger size = new AtomicInteger();
        lists.compute(key, (k, existing) -> {
            List<String> list = existing != null ? existing : new ArrayList<>();
            for (String v : values) {
                list.addFirst(v);
            }
            size.set(list.size());
            return list;
        });
        return size.get();
    }

    public int rpush(String key, List<String> values) {
        AtomicInteger size = new AtomicInteger();
        lists.compute(key, (k, existing) -> {
            List<String> list = existing != null ? existing : new ArrayList<>();
            list.addAll(values);
            size.set(list.size());
            return list;
        });
        return size.get();
    }

    public Optional<String> lpop(String key) {
        AtomicReference<String> popped = new AtomicReference<>();
        lists.computeIfPresent(key, (k, list) -> {
            if (!list.isEmpty()) {
                popped.set(list.removeFirst());
            }
            return list.isEmpty() ? null : list;
        });
        return Optional.ofNullable(popped.get());
    }

    public Optional<String> rpop(String key) {
        AtomicReference<String> popped = new AtomicReference<>();
        lists.computeIfPresent(key, (k, list) -> {
            if (!list.isEmpty()) {
                popped.set(list.removeLast());
            }
            return list.isEmpty() ? null : list;
        });
        return Optional.ofNullable(popped.get());
    }

    public int llen(String key) {
        AtomicInteger size = new AtomicInteger(0);
        lists.computeIfPresent(key, (k, list) -> {
            size.set(list.size());
            return list;
        });
        return size.get();
    }

    public List<String> lrange(String key, int start, int stop) {
        AtomicReference<List<String>> result = new AtomicReference<>(List.of());
        lists.computeIfPresent(key, (k, list) -> {
            result.set(slice(list, start, stop));
            return list;
        });
        return result.get();
    }

    // ---- SETS ----

    public int sadd(String key, List<String> members) {
        AtomicInteger added = new AtomicInteger();
        sets.compute(key, (k, existing) -> {
            Set<String> set = existing != null ? existing : new LinkedHashSet<>();
            for (String m : members) {
                if (set.add(m)) {
                    added.incrementAndGet();
                }
            }
            return set;
        });
        return added.get();
    }

    public int srem(String key, List<String> members) {
        AtomicInteger removed = new AtomicInteger();
        sets.computeIfPresent(key, (k, set) -> {
            for (String m : members) {
                if (set.remove(m)) {
                    removed.incrementAndGet();
                }
            }
            return set.isEmpty() ? null : set;
        });
        return removed.get();
    }

    public Set<String> smembers(String key) {
        AtomicReference<Set<String>> result = new AtomicReference<>(Set.of());
        sets.computeIfPresent(key, (k, set) -> {
            result.set(new LinkedHashSet<>(set));
            return set;
        });
        return result.get();
    }

    public boolean sismember(String key, String member) {
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        sets.computeIfPresent(key, (k, set) -> {
            found.set(set.contains(member));
            return set;
        });
        return found.get();
    }

    public int scard(String key) {
        AtomicInteger size = new AtomicInteger(0);
        sets.computeIfPresent(key, (k, set) -> {
            size.set(set.size());
            return set;
        });
        return size.get();
    }

    public Set<String> sunion(List<String> keys) {
        Set<String> result = new LinkedHashSet<>();
        for (String key : keys) {
            result.addAll(smembers(key));
        }
        return result;
    }

    public Set<String> sinter(List<String> keys) {
        if (keys.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>(smembers(keys.getFirst()));
        if (result.isEmpty()) {
            return Set.of();
        }
        for (int i = 1; i < keys.size(); i++) {
            Set<String> other = smembers(keys.get(i));
            if (other.isEmpty()) {
                return Set.of();
            }
            result.retainAll(other);
        }
        return result;
    }

    // ---- HASHES ----

    public int hset(String key, List<String> fieldValues) {
        if (fieldValues.size() % 2 != 0) {
            throw new InvalidArgumentException("wrong number of arguments for 'HSET' command");
        }
        AtomicInteger added = new AtomicInteger();
        hashes.compute(key, (k, existing) -> {
            Map<String, String> map = existing != null ? existing : new LinkedHashMap<>();
            for (int i = 0; i < fieldValues.size(); i += 2) {
                if (map.put(fieldValues.get(i), fieldValues.get(i + 1)) == null) {
                    added.incrementAndGet();
                }
            }
            return map;
        });
        return added.get();
    }

    public Optional<String> hget(String key, String field) {
        AtomicReference<String> value = new AtomicReference<>();
        hashes.computeIfPresent(key, (k, map) -> {
            value.set(map.get(field));
            return map;
        });
        return Optional.ofNullable(value.get());
    }

    public int hdel(String key, List<String> fields) {
        AtomicInteger removed = new AtomicInteger();
        hashes.computeIfPresent(key, (k, map) -> {
            for (String f : fields) {
                if (map.remove(f) != null) {
                    removed.incrementAndGet();
                }
            }
            return map.isEmpty() ? null : map;
        });
        return removed.get();
    }

    public Map<String, String> hgetall(String key) {
        AtomicReference<Map<String, String>> result = new AtomicReference<>(Map.of());
        hashes.computeIfPresent(key, (k, map) -> {
            result.set(new LinkedHashMap<>(map));
            return map;
        });
        return result.get();
    }

    public boolean hexists(String key, String field) {
        AtomicReference<Boolean> exists = new AtomicReference<>(false);
        hashes.computeIfPresent(key, (k, map) -> {
            exists.set(map.containsKey(field));
            return map;
        });
        return exists.get();
    }

    public int hlen(String key) {
        AtomicInteger size = new AtomicInteger(0);
        hashes.computeIfPresent(key, (k, map) -> {
            size.set(map.size());
            return map;
        });
        return size.get();
    }

    public long hincrby(String key, String field, long delta) {
        AtomicLong updated = new AtomicLong();
        hashes.compute(key, (k, existing) -> {
            Map<String, String> map = existing != null ? existing : new LinkedHashMap<>();
            long current = 0L;
            String prev = map.get(field);
            if (prev != null) {
                try {
                    current = Long.parseLong(prev);
                } catch (NumberFormatException e) {
                    throw new InvalidArgumentException("hash value is not an integer");
                }
            }
            long next;
            try {
                next = Math.addExact(current, delta);
            } catch (ArithmeticException e) {
                throw new InvalidArgumentException("increment or decrement would overflow");
            }
            map.put(field, Long.toString(next));
            updated.set(next);
            return map;
        });
        return updated.get();
    }

    // ---- SORTED SETS ----

    public int zadd(String key, List<String> scoreMembers) {
        if (scoreMembers.size() % 2 != 0) {
            throw new InvalidArgumentException("syntax error");
        }
        AtomicInteger added = new AtomicInteger();
        zsets.compute(key, (k, existing) -> {
            SortedSetData zset = existing != null ? existing : new SortedSetData();
            for (int i = 0; i < scoreMembers.size(); i += 2) {
                double score;
                try {
                    score = Double.parseDouble(scoreMembers.get(i));
                } catch (NumberFormatException e) {
                    throw new InvalidArgumentException("value is not a valid float");
                }
                if (zset.add(scoreMembers.get(i + 1), score)) {
                    added.incrementAndGet();
                }
            }
            return zset;
        });
        return added.get();
    }

    public int zrem(String key, List<String> members) {
        AtomicInteger removed = new AtomicInteger();
        zsets.computeIfPresent(key, (k, zset) -> {
            for (String m : members) {
                if (zset.remove(m)) {
                    removed.incrementAndGet();
                }
            }
            return zset.size() == 0 ? null : zset;
        });
        return removed.get();
    }

    public List<String> zrange(String key, int start, int stop) {
        AtomicReference<List<String>> result = new AtomicReference<>(List.of());
        zsets.computeIfPresent(key, (k, zset) -> {
            result.set(zset.range(start, stop));
            return zset;
        });
        return result.get();
    }

    public OptionalDouble zscore(String key, String member) {
        AtomicReference<OptionalDouble> result = new AtomicReference<>(OptionalDouble.empty());
        zsets.computeIfPresent(key, (k, zset) -> {
            result.set(zset.score(member));
            return zset;
        });
        return result.get();
    }

    public OptionalInt zrank(String key, String member) {
        AtomicReference<OptionalInt> result = new AtomicReference<>(OptionalInt.empty());
        zsets.computeIfPresent(key, (k, zset) -> {
            result.set(zset.rank(member));
            return zset;
        });
        return result.get();
    }

    public int zcard(String key) {
        AtomicInteger size = new AtomicInteger(0);
        zsets.computeIfPresent(key, (k, zset) -> {
            size.set(zset.size());
            return zset;
        });
        return size.get();
    }

    // ---- COMMON ----

    public Optional<DataType> getType(String key) {
        if (lists.containsKey(key)) return Optional.of(DataType.LIST);
        if (sets.containsKey(key)) return Optional.of(DataType.SET);
        if (hashes.containsKey(key)) return Optional.of(DataType.HASH);
        if (zsets.containsKey(key)) return Optional.of(DataType.ZSET);
        return Optional.empty();
    }

    public void clear() {
        lists.clear();
        sets.clear();
        hashes.clear();
        zsets.clear();
    }

    private static List<String> slice(List<String> source, int start, int stop) {
        int size = source.size();
        if (size == 0) {
            return List.of();
        }
        int s = start < 0 ? size + start : start;
        int e = stop < 0 ? size + stop : stop;
        if (s < 0) s = 0;
        if (e >= size) e = size - 1;
        if (s > e || s >= size) {
            return List.of();
        }
        return List.copyOf(source.subList(s, e + 1));
    }
}
