package com.quickbites.shared;

public class TooManyRequests extends RuntimeException {
    private final long retryAfter;
    public TooManyRequests(long seconds) { retryAfter = seconds; }
    long retryAfter() { return retryAfter; }
}
