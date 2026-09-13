package com.controllergtnh.transport;

/**
 * A transport could not be prepared.
 *
 * <p>
 * Every failure mode on this path is an installation or environment problem the player has
 * to act on -- missing nested jar, unreadable temp directory, a JNA too old for hid4java --
 * so they are reported as one checked type with a message that says what to do, rather than
 * as a {@code ClassNotFoundException} or a JNA static-initializer {@code Error} that a player
 * cannot act on.
 */
public class TransportException extends Exception {

    private static final long serialVersionUID = 1L;

    public TransportException(String message) {
        super(message);
    }

    public TransportException(String message, Throwable cause) {
        super(message, cause);
    }
}
