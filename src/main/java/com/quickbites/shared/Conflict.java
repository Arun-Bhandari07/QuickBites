package com.quickbites.shared;

public class Conflict extends RuntimeException {
    private final String code;
    public Conflict(String code, String message) {
        super(message);
        this.code = code;
    }
    public String code() { return code; }
}
