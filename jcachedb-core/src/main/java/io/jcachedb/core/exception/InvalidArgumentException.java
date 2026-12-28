package io.jcachedb.core.exception;

/**
 * Thrown when a caller supplies an invalid key, value, or operation argument.
 */
public class InvalidArgumentException extends StorageException {

    /**
     * Creates a new exception indicating why the argument is invalid.
     *
     * @param message validation error message
     */
    public InvalidArgumentException(String message) {
        super(message);
    }
}
