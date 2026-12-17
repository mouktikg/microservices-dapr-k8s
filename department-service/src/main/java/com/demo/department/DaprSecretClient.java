package com.demo.department;

import io.dapr.client.DaprClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

/**
 * Reads secrets through the Dapr secrets API. With the Kubernetes secret
 * store, the answer holds every key of the Kubernetes Secret with that name,
 * already base64-decoded.
 */
@Component
public class DaprSecretClient {

    private final DaprClient dapr;
    private final String store;
    private final Duration timeout;

    public DaprSecretClient(
            DaprClient dapr,
            @Value("${dapr.secret.store:department-secretstore}") String store,
            @Value("${dapr.secret.timeout:5s}") Duration timeout) {
        this.dapr = dapr;
        this.store = store;
        this.timeout = timeout;
    }

    /**
     * All keys of the secret. Throws SecretReadException when the sidecar
     * can't be reached, doesn't answer in time, or the secret is missing or
     * not readable.
     */
    public Map<String, String> getSecret(String name) {
        try {
            return dapr.getSecret(store, name)
                    .timeout(timeout)
                    .block();
        } catch (RuntimeException e) {
            throw new SecretReadException("Reading secret " + name + " failed", e);
        }
    }

    /** One key of the secret, or null if the secret has no such key. */
    public String getSecretValue(String name, String key) {
        return getSecret(name).get(key);
    }
}
