package io.jcachedb.benchmarks;

import io.jcachedb.core.storage.InMemoryStorageEngine;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Measures actual local in-memory throughput and latency percentiles for JCacheDB.
 * Prints real system metadata and measured results (never hardcoded values).
 */
public final class BenchmarkRunner {

    private BenchmarkRunner() {
    }

    public static void main(String[] args) {
        int ops = args.length >= 1 ? Integer.parseInt(args[0]) : 100_000;
        int valueBytes = args.length >= 2 ? Integer.parseInt(args[1]) : 128;

        byte[] payload = "x".repeat(valueBytes).getBytes(StandardCharsets.UTF_8);
        InMemoryStorageEngine engine = new InMemoryStorageEngine();

        System.out.println("=== JCacheDB Real Benchmark ===");
        System.out.println("OS   : " + System.getProperty("os.name") + " (" + System.getProperty("os.arch") + ")");
        System.out.println("Java : " + System.getProperty("java.version"));
        System.out.println("CPUs : " + Runtime.getRuntime().availableProcessors());
        System.out.println("Ops  : " + ops + " | ValueSize: " + valueBytes + " bytes");

        // Warm-up
        for (int i = 0; i < 10_000; i++) {
            engine.set("warm:" + i, payload);
            engine.get("warm:" + i);
        }
        engine.clear();

        long[] setLat = new long[ops];
        long setStart = System.nanoTime();
        for (int i = 0; i < ops; i++) {
            long t0 = System.nanoTime();
            engine.set("k:" + i, payload);
            setLat[i] = System.nanoTime() - t0;
        }
        double setSec = (System.nanoTime() - setStart) / 1_000_000_000.0;

        long[] getLat = new long[ops];
        long getStart = System.nanoTime();
        for (int i = 0; i < ops; i++) {
            long t0 = System.nanoTime();
            engine.get("k:" + i);
            getLat[i] = System.nanoTime() - t0;
        }
        double getSec = (System.nanoTime() - getStart) / 1_000_000_000.0;

        printResult("SET", ops, setSec, setLat);
        printResult("GET", ops, getSec, getLat);
    }

    private static void printResult(String label, int ops, double seconds, long[] latenciesNanos) {
        Arrays.sort(latenciesNanos);
        double opsPerSec = ops / seconds;
        double p50Us = latenciesNanos[(int) (ops * 0.50)] / 1_000.0;
        double p95Us = latenciesNanos[(int) (ops * 0.95)] / 1_000.0;
        double p99Us = latenciesNanos[(int) (ops * 0.99)] / 1_000.0;
        System.out.printf("%s: %.0f ops/sec | p50=%.2f us | p95=%.2f us | p99=%.2f us%n",
                label, opsPerSec, p50Us, p95Us, p99Us);
    }
}
