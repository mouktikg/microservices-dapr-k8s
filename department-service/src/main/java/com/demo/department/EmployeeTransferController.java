package com.demo.department;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static com.demo.department.EventProcessor.isPositiveInt;

/** Receives department moves from the employee-transfers topic. */
@RestController
public class EmployeeTransferController {

    static final String TOPIC = "employee-transfers";

    private final EventProcessor processor;

    public EmployeeTransferController(EventProcessor processor) {
        this.processor = processor;
        processor.registerTopic(TOPIC);
    }

    @PostMapping("/events/employee-transfers")
    public Map<String, String> handleEmployeeTransfer(@RequestBody JsonNode event) {
        return processor.process(TOPIC, event,
                EmployeeTransferController::isValid,
                transfer -> "id=" + transfer.path("id").asInt()
                        + ", fromDepartmentId=" + transfer.path("fromDepartmentId").asInt()
                        + ", toDepartmentId=" + transfer.path("toDepartmentId").asInt());
    }

    private static boolean isValid(JsonNode transfer) {
        return isPositiveInt(transfer.path("id"))
                && isPositiveInt(transfer.path("fromDepartmentId"))
                && isPositiveInt(transfer.path("toDepartmentId"));
    }
}
