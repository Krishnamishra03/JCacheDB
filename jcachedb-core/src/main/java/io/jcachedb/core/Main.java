package io.jcachedb.core;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.core.storage.StorageEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Phase 1 entry point demonstrating core in-memory storage engine operations.
 */
public final class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private Main() {
    }

    /**
     * Runs the Phase 1 verification sequence against {@link InMemoryStorageEngine}.
     *
     * @param args unused command-line arguments
     */
    public static void main(String[] args) {
        log.info("Starting JCacheDB Core (Phase 1)");
        StorageEngine engine = new InMemoryStorageEngine();

        engine.set("name", "Krishna");
        System.out.println("SET name Krishna -> OK");

        System.out.println("GET name -> " + engine.getString("name").orElse("NIL"));

        engine.set("city", "Indore");
        System.out.println("SET city Indore -> OK");

        System.out.println("GET city -> " + engine.getString("city").orElse("NIL"));

        System.out.println("EXISTS name -> " + (engine.exists("name") ? 1 : 0));

        System.out.println("DEL name -> " + (engine.delete("name") ? 1 : 0));

        System.out.println("GET name -> " + engine.getString("name").orElse("NIL"));

        System.out.println("DBSIZE -> " + engine.size());

        log.info("JCacheDB Core Phase 1 verification sequence complete.");
    }
}
