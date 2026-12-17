package com.demo.department;

import io.dapr.client.DaprClient;
import io.dapr.client.DaprClientBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DaprConfig {

    // One client for the whole app. It finds the sidecar through the
    // DAPR_HTTP_PORT and DAPR_GRPC_PORT variables that Dapr puts in the pod
    // (3500 and 50001 if they are missing). Spring closes it on shutdown.
    @Bean
    public DaprClient daprClient() {
        return new DaprClientBuilder().build();
    }
}
