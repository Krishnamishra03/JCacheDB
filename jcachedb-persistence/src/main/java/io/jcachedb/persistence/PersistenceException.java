package io.jcachedb.persistence;

/**
 * Thrown when snapshot or AOF persistence encounters I/O, format, or checksum errors.
 */
public class PersistenceException extends RuntimeException {

    public PersistenceException(String message) {
        super(message);
    }

    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
