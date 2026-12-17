package com.demo.department;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SecretCheckController.class)
@ExtendWith(OutputCaptureExtension.class)
class SecretCheckControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DaprSecretClient secretClient;

    @Test
    void returnsKeyNamesButNotValues() throws Exception {
        when(secretClient.getSecret("department-service-secrets"))
                .thenReturn(Map.of("db-password", "s3cr3t", "api-key", "abc123"));

        mockMvc.perform(get("/departments/secret-check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0]").value("api-key"))
                .andExpect(jsonPath("$.keys[1]").value("db-password"))
                .andExpect(content().string(not(containsString("s3cr3t"))))
                .andExpect(content().string(not(containsString("abc123"))));
    }

    @Test
    void sidecarErrorGives503AndLogsTheCause(CapturedOutput output) throws Exception {
        when(secretClient.getSecret("department-service-secrets"))
                .thenThrow(new SecretReadException("Reading secret failed",
                        new IllegalStateException("Connection refused")));

        mockMvc.perform(get("/departments/secret-check"))
                .andExpect(status().isServiceUnavailable());
        assertThat(output).contains("IllegalStateException: Connection refused");
    }
}
