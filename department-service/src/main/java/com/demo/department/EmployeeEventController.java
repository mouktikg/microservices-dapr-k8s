package com.demo.department;

import com.fasterxml.jackson.databind.JsonNode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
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

    private static final String CREATED_TOPIC = "employee-events";
    private static final String TRANSFERRED_TOPIC = "employee-transfers";

    private final MeterRegistry registry;

    public EmployeeEventController(MeterRegistry registry) {
        this.registry = registry;

        // Register up front so the counters show as 0 before the first event
        for (String topic : List.of(CREATED_TOPIC, TRANSFERRED_TOPIC)) {
            counter(topic, "accepted");
            counter(topic, "rejected");
        }
    }

    @PostMapping("/events/employees")
    public Map<String, String> handleEmployeeEvent(@RequestBody JsonNode event) {

        // Dapr delivers a CloudEvent envelope by default
        JsonNode employee = event.path("data");

        if (!isValid(employee)) {
            counter(CREATED_TOPIC, "rejected").increment();
            log.warn("Invalid employee event rejected: eventId={}, data={}",
                    event.path("id").asText(), employee);
            return DROP;
        }

        counter(CREATED_TOPIC, "accepted").increment();
        log.info(
                "Employee event received: eventId={}, id={}, name={}, departmentId={}",
                event.path("id").asText(),
                employee.path("id").asInt(),
                employee.path("name").asText(),
                employee.path("departmentId").asInt()
        );

        return SUCCESS;
    }

    @PostMapping("/events/employee-transfers")
    public Map<String, String> handleEmployeeTransfer(@RequestBody JsonNode event) {

        JsonNode transfer = event.path("data");

        if (!isValidTransfer(transfer)) {
            counter(TRANSFERRED_TOPIC, "rejected").increment();
            log.warn("Invalid employee transfer rejected: eventId={}, data={}",
                    event.path("id").asText(), transfer);
            return DROP;
        }

        counter(TRANSFERRED_TOPIC, "accepted").increment();
        log.info(
                "Employee transfer received: eventId={}, id={}, fromDepartmentId={}, toDepartmentId={}",
                event.path("id").asText(),
                transfer.path("id").asInt(),
                transfer.path("fromDepartmentId").asInt(),
                transfer.path("toDepartmentId").asInt()
        );

        return SUCCESS;
    }

    private Counter counter(String topic, String result) {
        return Counter.builder("employee.events.consumed")
                .description("Employee events received from Kafka")
                .tag("topic", topic)
                .tag("result", result)
                .register(registry);
    }

    private static boolean isValidTransfer(JsonNode transfer) {
        return isPositiveInt(transfer.path("id"))
                && isPositiveInt(transfer.path("fromDepartmentId"))
                && isPositiveInt(transfer.path("toDepartmentId"));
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
