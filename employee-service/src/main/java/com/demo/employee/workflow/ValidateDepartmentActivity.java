package com.demo.employee.workflow;

import com.demo.employee.DepartmentDaprClient;
import io.dapr.workflows.WorkflowActivity;
import io.dapr.workflows.WorkflowActivityContext;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Asks department-service (through Dapr service invocation) whether a
 * department ID exists. Input: the department ID. Output: true or false.
 * A failed call throws, so the workflow's retry policy runs it again.
 */
@Component
public class ValidateDepartmentActivity implements WorkflowActivity {

    public static final String NAME = "ValidateDepartment";

    private final DepartmentDaprClient departments;

    public ValidateDepartmentActivity(DepartmentDaprClient departments) {
        this.departments = departments;
    }

    @Override
    public Object run(WorkflowActivityContext ctx) {
        int departmentId = ctx.getInput(Integer.class);
        Object list = departments.getDepartments().get("departments");

        if (list instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> department
                        && department.get("id") instanceof Number id
                        && id.intValue() == departmentId) {
                    return true;
                }
            }
        }
        return false;
    }
}
