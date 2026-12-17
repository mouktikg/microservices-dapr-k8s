package com.demo.department;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.TreeSet;

/**
 * Shows whether the app can read its secret through Dapr. Only the key names
 * are returned, never the values.
 */
@RestController
public class SecretCheckController {

    private static final Logger log = LoggerFactory.getLogger(SecretCheckController.class);

    private final DaprSecretClient secretClient;
    private final String secretName;

    public SecretCheckController(
            DaprSecretClient secretClient,
            @Value("${dapr.secret.name:department-service-secrets}") String secretName) {
        this.secretClient = secretClient;
        this.secretName = secretName;
    }

    @GetMapping("/departments/secret-check")
    public ResponseEntity<Map<String, Object>> secretCheck() {
        try {
            Map<String, String> secret = secretClient.getSecret(secretName);
            return ResponseEntity.ok(Map.of(
                    "secret", secretName,
                    "keys", new TreeSet<>(secret.keySet())));
        } catch (SecretReadException e) {
            // The innermost cause says why: not found, access denied, timeout...
            // It stays in the log only, the response doesn't show it
            log.warn("Could not read secret {} through Dapr: {}", secretName,
                    NestedExceptionUtils.getMostSpecificCause(e).toString());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "secret", secretName,
                    "error", "Could not read the secret through Dapr"));
        }
    }
}
