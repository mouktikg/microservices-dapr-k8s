package com.demo.department;

import com.fasterxml.jackson.databind.JsonNode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Receives employee events through Dapr Pub/Sub.
 *
 * The response tells Dapr what to do with the event:
 * SUCCESS - done
 * DROP    - never going to work, send to the dead-letter topic without retrying
 * Any unhandled exception becomes a 500, which Dapr retries (see resiliency.yml).
 */
@RestController
public class EmployeeEventController {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeEventController.class);

    private static final Map<String, String> SUCCESS = Map.of("status", "SUCCESS");
    private static final Map<String, String> DROP = Map.of("status", "DROP");

    private final Counter accepted;
    private final Counter rejected;

    public EmployeeEventController(MeterRegistry registry) {
        this.accepted = Counter.builder("employee.events.consumed")
                .description("Employee events received from Kafka")
                .tag("result", "accepted")
                .register(registry);
        this.rejected = Counter.builder("employee.events.consumed")
                .description("Employee events received from Kafka")
                .tag("result", "rejected")
                .register(registry);
    }

    @PostMapping("/events/employees")
    public Map<String, String> handleEmployeeEvent(@RequestBody JsonNode event) {

        // Dapr delivers a CloudEvent envelope by default
        JsonNode employee = event.path("data");

        if (!isValid(employee)) {
            rejected.increment();
            log.warn("Invalid employee event rejected: eventId={}, data={}",
                    event.path("id").asText(), employee);
            return DROP;
        }

        accepted.increment();
        log.info(
                "Employee event received: eventId={}, id={}, name={}, departmentId={}",
                event.path("id").asText(),
                employee.path("id").asInt(),
                employee.path("name").asText(),
                employee.path("departmentId").asInt()
        );

        return SUCCESS;
    }

    private static boolean isValid(JsonNode employee) {
        return isPositiveInt(employee.path("id"))
                && employee.path("name").isTextual()
                && !employee.path("name").asText().isBlank()
                && isPositiveInt(employee.path("departmentId"));
    }

    private static boolean isPositiveInt(JsonNode node) {
        return node.isIntegralNumber()
                && node.canConvertToInt()
                && node.asInt() > 0;
    }
}
