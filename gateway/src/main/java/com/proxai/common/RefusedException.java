package com.proxai.common;

import org.springframework.http.HttpStatus;

/** We understood the request, but the answer is no. The message is shown to the caller. */
public class RefusedException extends RuntimeException {

    private final HttpStatus status;

    public RefusedException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
