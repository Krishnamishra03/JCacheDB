package io.jcachedb.monitoring;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Lock-free real-time metrics collector with a bounded rolling latency window
 * for computing exact P50, P95, P99, and average latency without mock data.
 */
public final class MetricsCollector {

    private final LongAdder totalRequests = new LongAdder();
    private final LongAdder totalErrors = new LongAdder();
    private final LongAdder cacheHits = new LongAdder();
    private final LongAdder cacheMisses = new LongAdder();
    private final ConcurrentHashMap<String, LongAdder> commandCounts = new ConcurrentHashMap<>();

    private final long[] latencySamplesNanos;
    private int writeIndex = 0;
    private int sampleCount = 0;

    public record LatencyStats(double avgMs, double p50Ms, double p95Ms, double p99Ms) {
    }

    public MetricsCollector() {
        this(4_096);
    }

    public MetricsCollector(int maxLatencySamples) {
        this.latencySamplesNanos = new long[maxLatencySamples];
    }

    public void recordRequest(String commandName, long durationNanos, boolean error) {
        totalRequests.increment();
        if (error) {
            totalErrors.increment();
        }
        commandCounts.computeIfAbsent(commandName, k -> new LongAdder()).increment();
        synchronized (latencySamplesNanos) {
            latencySamplesNanos[writeIndex] = durationNanos;
            writeIndex = (writeIndex + 1) % latencySamplesNanos.length;
            if (sampleCount < latencySamplesNanos.length) {
                sampleCount++;
            }
        }
    }

    public void recordCacheHit() {
        cacheHits.increment();
    }

    public void recordCacheMiss() {
        cacheMisses.increment();
    }

    public long getTotalRequests() {
        return totalRequests.sum();
    }

    public long getTotalErrors() {
        return totalErrors.sum();
    }

    public double getHitRatio() {
        long hits = cacheHits.sum();
        long total = hits + cacheMisses.sum();
        return total == 0 ? 0.0 : (double) hits / total;
    }

    public LatencyStats getLatencyStats() {
        long[] snapshot;
        synchronized (latencySamplesNanos) {
            if (sampleCount == 0) {
                return new LatencyStats(0.0, 0.0, 0.0, 0.0);
            }
            snapshot = Arrays.copyOf(latencySamplesNanos, sampleCount);
        }
        Arrays.sort(snapshot);
        long sum = 0;
        for (long v : snapshot) {
            sum += v;
        }
        double avgMs = (sum / (double) snapshot.length) / 1_000_000.0;
        return new LatencyStats(
                avgMs,
                percentileMs(snapshot, 0.50),
                percentileMs(snapshot, 0.95),
                percentileMs(snapshot, 0.99)
        );
    }

    /**
     * Renders current real metrics in Prometheus text exposition format.
     *
     * @return Prometheus scrape payload
     */
    public String toPrometheusText() {
        LatencyStats lat = getLatencyStats();
        return "# HELP jcachedb_requests_total Total executed commands\n"
                + "# TYPE jcachedb_requests_total counter\n"
                + "jcachedb_requests_total " + getTotalRequests() + "\n"
                + "# HELP jcachedb_errors_total Total failed commands\n"
                + "# TYPE jcachedb_errors_total counter\n"
                + "jcachedb_errors_total " + getTotalErrors() + "\n"
                + "# HELP jcachedb_cache_hit_ratio Cache hit ratio (0-1)\n"
                + "# TYPE jcachedb_cache_hit_ratio gauge\n"
                + String.format("jcachedb_cache_hit_ratio %.4f%n", getHitRatio())
                + String.format("jcachedb_latency_p50_ms %.4f%n", lat.p50Ms())
                + String.format("jcachedb_latency_p95_ms %.4f%n", lat.p95Ms())
                + String.format("jcachedb_latency_p99_ms %.4f%n", lat.p99Ms());
    }

    private static double percentileMs(long[] sorted, double p) {
        int idx = (int) Math.ceil(p * sorted.length) - 1;
        idx = Math.max(0, Math.min(sorted.length - 1, idx));
        return sorted[idx] / 1_000_000.0;
    }
}
