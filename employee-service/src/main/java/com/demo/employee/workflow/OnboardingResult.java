package com.demo.employee.workflow;

/** Workflow output: ONBOARDED, or REJECTED with the reason. */
public record OnboardingResult(
        String outcome,
        String reason
) {

    public static final String ONBOARDED = "ONBOARDED";
    public static final String REJECTED = "REJECTED";

    static OnboardingResult onboarded() {
        return new OnboardingResult(ONBOARDED, null);
    }

    static OnboardingResult rejected(String reason) {
        return new OnboardingResult(REJECTED, reason);
    }
}
