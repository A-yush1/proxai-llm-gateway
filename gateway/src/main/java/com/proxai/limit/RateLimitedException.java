package com.proxai.limit;

public class RateLimitedException extends RuntimeException {

    private final long waitSeconds;

    public RateLimitedException(long waitSeconds) {
        super("Too many requests. Try again in " + waitSeconds + " s.");
        this.waitSeconds = waitSeconds;
    }

    public long waitSeconds() {
        return waitSeconds;
    }
}
