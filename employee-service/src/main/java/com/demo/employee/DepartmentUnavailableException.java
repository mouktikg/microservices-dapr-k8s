package com.demo.employee;

public class DepartmentUnavailableException extends RuntimeException {

    public DepartmentUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
