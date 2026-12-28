package io.jcachedb.core.exception;

/**
 * Base runtime exception for all errors originating inside the JCacheDB storage engine.
 */
public class StorageException extends RuntimeException {

    /**
     * Creates a new storage exception with a descriptive message.
     *
     * @param message explanation of the storage failure
     */
    public StorageException(String message) {
        super(message);
    }

    /**
     * Creates a new storage exception with a message and underlying cause.
     *
     * @param message explanation of the storage failure
     * @param cause   root cause of the failure
     */
    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
