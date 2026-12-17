package dev.showcase.service;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    public static <T> T required(T value) {
        if (value == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        }
        return value;
    }

    public static void requireChange(int count) {
        if (count == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        }
    }
}
