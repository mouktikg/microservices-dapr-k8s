package com.demo.employee;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(ApiExceptionHandler.class);

    // 503 tells the client that the event was not confirmed and it can retry
    @ExceptionHandler(EventPublishException.class)
    public ResponseEntity<Map<String, String>> handlePublishFailure(
            EventPublishException e) {

        log.error("Employee event could not be published", e);

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(
                Map.of("message",
                        "Employee event could not be published, please retry")
        );
    }
}
