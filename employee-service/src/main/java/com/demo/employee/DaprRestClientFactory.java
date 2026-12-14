package com.demo.employee;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

final class DaprRestClientFactory {

    // The sidecar is on localhost, so connecting should be almost instant
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);

    private DaprRestClientFactory() {
    }

    static RestClient create(Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);

        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }
}
