package com.demo.department;

public class SecretReadException extends RuntimeException {

    public SecretReadException(String message, Throwable cause) {
        super(message, cause);
    }
}
