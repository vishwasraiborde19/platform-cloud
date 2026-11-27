package com.platform.datamanagement;

/** The KMS refused or failed the request. {@code status} is the HTTP status, or 0 if the server could not be reached. */
public class DataProtectionException extends RuntimeException {

    private final int status;

    public DataProtectionException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public DataProtectionException(int status, String message) {
        this(status, message, null);
    }

    public int status() {
        return status;
    }
}
