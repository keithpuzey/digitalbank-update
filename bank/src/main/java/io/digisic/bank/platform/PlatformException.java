package io.digisic.bank.platform;

/** A validation or business-rule failure whose message is safe to show to the user. */
public class PlatformException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int status;

    public PlatformException(String message) { this(message, 400); }

    public PlatformException(String message, int status) {
        super(message);
        this.status = status;
    }

    public int getStatus() { return status; }
}
