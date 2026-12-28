package io.jcachedb.monitoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MetricsCollectorTest {

    @Test
    void shouldComputeHitRatioPercentilesAndPrometheusOutput() {
        MetricsCollector metrics = new MetricsCollector(100);
        for (int i = 1; i <= 100; i++) {
            metrics.recordRequest("GET", i * 1_000_000L, false);
        }
        metrics.recordRequest("SET", 5_000_000L, true);
        metrics.recordCacheHit();
        metrics.recordCacheHit();
        metrics.recordCacheHit();
        metrics.recordCacheMiss();

        MetricsCollector.LatencyStats stats = metrics.getLatencyStats();
        assertThat(metrics.getTotalRequests()).isEqualTo(101L);
        assertThat(metrics.getTotalErrors()).isEqualTo(1L);
        assertThat(metrics.getHitRatio()).isEqualTo(0.75);
        assertThat(stats.p50Ms()).isEqualTo(50.0);
        assertThat(stats.p95Ms()).isEqualTo(95.0);
        assertThat(stats.p99Ms()).isEqualTo(99.0);

        String prom = metrics.toPrometheusText();
        assertThat(prom).contains("jcachedb_requests_total 101");
        assertThat(prom).contains("jcachedb_cache_hit_ratio 0.7500");
        assertThat(prom).contains("jcachedb_latency_p99_ms");
    }
}
