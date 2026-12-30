package com.neu.CoursePlatform.integration;

/** Error surfaced by the integration API; status is the HTTP status the browser receives. */
public class IntegrationException extends RuntimeException {
    private final int status;

    public IntegrationException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
