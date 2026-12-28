package io.jcachedb.core.db;

import io.jcachedb.core.exception.InvalidArgumentException;
import io.jcachedb.core.storage.InMemoryStorageEngine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseManagerTest {

    @Test
    void shouldCreateAgridootAndVerifyPhaseOneSequenceAndNamespaceIsolation() {
        DatabaseManager manager = new DatabaseManager();
        DatabaseManager.ManagedDatabase agridoot = manager.createDatabase("agridoot");
        DatabaseManager.ManagedDatabase rapid = manager.createDatabase("rapid");

        InMemoryStorageEngine db = agridoot.getStorageEngine();
        db.set("name", "Krishna");
        assertThat(db.getString("name")).contains("Krishna");
        db.set("city", "Indore");
        assertThat(db.getString("city")).contains("Indore");
        assertThat(db.exists("name")).isTrue();
        assertThat(db.delete("name")).isTrue();
        assertThat(db.getString("name")).isEmpty();
        assertThat(db.size()).isEqualTo(1);

        // Namespace isolation: rapid must not see agridoot's keys
        assertThat(rapid.getStorageEngine().exists("city")).isFalse();
        assertThat(rapid.getStorageEngine().size()).isZero();

        manager.renameDatabase("rapid", "rapid_v2");
        assertThat(manager.listDatabaseNames()).containsExactly("agridoot", "default", "rapid_v2");
        assertThat(manager.dropDatabase("rapid_v2")).isTrue();
    }

    @Test
    void shouldRejectDirectoryTraversalDuplicatesAndDroppingDefault() {
        DatabaseManager manager = new DatabaseManager();
        assertThatThrownBy(() -> manager.createDatabase("../evil"))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> manager.createDatabase("bad/name"))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> manager.createDatabase("default"))
                .isInstanceOf(InvalidArgumentException.class);
        assertThatThrownBy(() -> manager.dropDatabase("default"))
                .isInstanceOf(InvalidArgumentException.class);
    }
}
