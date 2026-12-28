package io.jcachedb.protocol;

/**
 * Thrown when incoming or outgoing data violates RESP2 protocol syntax or safety limits.
 */
public class ProtocolException extends RuntimeException {

    public ProtocolException(String message) {
        super(message);
    }

    public ProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
