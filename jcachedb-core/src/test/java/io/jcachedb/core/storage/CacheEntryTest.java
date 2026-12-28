package io.jcachedb.core.storage;

import io.jcachedb.core.exception.InvalidArgumentException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CacheEntryTest {

    @Test
    void shouldDefensivelyCopyValueOnConstructionAndRead() {
        byte[] input = "hello".getBytes(StandardCharsets.UTF_8);
        CacheEntry entry = new CacheEntry("greeting", input, DataType.STRING, 1_000L, CacheEntry.NO_EXPIRATION, 1L);

        // Mutate original caller array after construction
        input[0] = 'X';
        assertThat(entry.getValueAsString()).isEqualTo("hello");

        // Mutate array returned by getter
        byte[] readBack = entry.getValue();
        readBack[0] = 'Z';
        assertThat(entry.getValueAsString()).isEqualTo("hello");
    }

    @Test
    void shouldInitializeAndUpdateAccessMetadata() {
        CacheEntry entry = new CacheEntry("k", "val".getBytes(StandardCharsets.UTF_8), DataType.STRING, 100L, CacheEntry.NO_EXPIRATION, 7L);

        assertThat(entry.getDataType()).isEqualTo(DataType.STRING);
        assertThat(entry.getCreatedAtMillis()).isEqualTo(100L);
        assertThat(entry.getLastAccessAtMillis()).isEqualTo(100L);
        assertThat(entry.getExpiresAtMillis()).isEqualTo(CacheEntry.NO_EXPIRATION);
        assertThat(entry.getAccessFrequency()).isEqualTo(1L);
        assertThat(entry.getVersion()).isEqualTo(7L);
        assertThat(entry.getValueLength()).isEqualTo(3);
        assertThat(entry.getEstimatedMemoryBytes()).isGreaterThan(4L);

        entry.recordAccess(250L);
        assertThat(entry.getLastAccessAtMillis()).isEqualTo(250L);
        assertThat(entry.getAccessFrequency()).isEqualTo(2L);

        // Older timestamp must not move lastAccessAtMillis backwards
        entry.recordAccess(150L);
        assertThat(entry.getLastAccessAtMillis()).isEqualTo(250L);
        assertThat(entry.getAccessFrequency()).isEqualTo(3L);
    }

    @Test
    void shouldEvaluateExpirationCorrectly() {
        CacheEntry persistent = new CacheEntry("p", new byte[]{1}, DataType.STRING, 100L, CacheEntry.NO_EXPIRATION, 1L);
        assertThat(persistent.isExpired(Long.MAX_VALUE)).isFalse();

        CacheEntry expiring = new CacheEntry("e", new byte[]{1}, DataType.STRING, 100L, 500L, 2L);
        assertThat(expiring.isExpired(499L)).isFalse();
        assertThat(expiring.isExpired(500L)).isTrue();
        assertThat(expiring.isExpired(501L)).isTrue();
    }

    @Test
    void shouldRejectInvalidConstructorArguments() {
        assertThatThrownBy(() -> new CacheEntry(null, new byte[]{1}, DataType.STRING, 0L, -1L, 1L))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> new CacheEntry("", new byte[]{1}, DataType.STRING, 0L, -1L, 1L))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> new CacheEntry("k", null, DataType.STRING, 0L, -1L, 1L))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> new CacheEntry("k", new byte[]{1}, null, 0L, -1L, 1L))
                .isInstanceOf(InvalidArgumentException.class);
    }
}
