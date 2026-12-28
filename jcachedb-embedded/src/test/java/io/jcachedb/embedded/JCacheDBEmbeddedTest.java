package io.jcachedb.embedded;

import io.jcachedb.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JCacheDBEmbeddedTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldPersistTenThousandRecordsAcrossRestartAndEnforceFileLock() {
        Path dbDir = tempDir.resolve("agridoot");

        try (JCacheDB db = JCacheDB.open(dbDir.toString())) {
            // Concurrent open on same directory must fail due to OS file lock
            assertThatThrownBy(() -> JCacheDB.open(dbDir.toString()))
                    .isInstanceOf(PersistenceException.class)
                    .hasMessageContaining("locked");

            db.set("name", "Krishna");
            assertThat(db.get("name")).isEqualTo("Krishna");
            db.set("city", "Indore");
            assertThat(db.delete("city")).isTrue();

            for (int i = 0; i < 10_000; i++) {
                db.set("rec:" + i, "val:" + i);
            }
            assertThat(db.size()).isEqualTo(10_001);
        }

        // Reopen after close -> all 10,001 records restored intact
        try (JCacheDB reopened = JCacheDB.open(dbDir.toString())) {
            assertThat(reopened.size()).isEqualTo(10_001);
            assertThat(reopened.get("name")).isEqualTo("Krishna");
            assertThat(reopened.get("city")).isNull();
            assertThat(reopened.get("rec:0")).isEqualTo("val:0");
            assertThat(reopened.get("rec:9999")).isEqualTo("val:9999");
        }
    }

    @Test
    void shouldSupportInMemoryOnlyMode() {
        try (JCacheDB db = JCacheDB.inMemory()) {
            db.set("k", "v");
            assertThat(db.get("k")).isEqualTo("v");
            assertThat(db.increment("counter")).isEqualTo(1L);
            assertThat(db.flush()).isZero();
            assertThat(db.getDirectory()).isNull();
        }
    }
}
