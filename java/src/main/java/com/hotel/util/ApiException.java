package com.hotel.util;

/** A business or validation error that is safe to show to the user. */
public class ApiException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final String code;

    public ApiException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
