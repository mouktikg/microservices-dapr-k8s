package com.demo.department;

import com.fasterxml.jackson.databind.JsonNode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Shared handling for events that Dapr Pub/Sub delivers from Kafka.
 *
 * Dapr hands over the events of one partition one at a time, and only commits
 * an event's offset after this returns. Different partitions run in parallel,
 * up to the sidecar's app-max-concurrency. The response tells Dapr what to do:
 * SUCCESS   - done, commit the offset
 * DROP      - never going to work, send to the dead-letter topic without retrying
 * exception - becomes a 500, which Dapr retries (resiliency.yml) before it moves
 *             on to the next event of that partition, so the order is kept
 */
@Component
public class EventProcessor {

    private static final Logger log = LoggerFactory.getLogger(EventProcessor.class);

    static final Map<String, String> SUCCESS = Map.of("status", "SUCCESS");
    static final Map<String, String> DROP = Map.of("status", "DROP");

    private final MeterRegistry registry;
    private final Duration processingDelay;
    private final AtomicInteger inFlight = new AtomicInteger();

    public EventProcessor(
            MeterRegistry registry,
            @Value("${app.processing-delay:0ms}") Duration processingDelay) {
        this.registry = registry;
        this.processingDelay = processingDelay;
        Gauge.builder("employee.events.in.flight", inFlight, AtomicInteger::get)
                .description("Events being processed right now")
                .register(registry);
    }

    /** Registers the topic's counters so they show as 0 before the first event. */
    void registerTopic(String topic) {
        counter(topic, "accepted");
        counter(topic, "rejected");
    }

    Map<String, String> process(
            String topic,
            JsonNode cloudEvent,
            Predicate<JsonNode> isValid,
            Function<JsonNode, String> describe) {

        // Dapr delivers a CloudEvent envelope by default
        JsonNode data = cloudEvent.path("data");
        String eventId = cloudEvent.path("id").asText();

        if (!isValid.test(data)) {
            counter(topic, "rejected").increment();
            log.warn("Invalid event rejected: topic={}, eventId={}, data={}",
                    topic, eventId, data);
            return DROP;
        }

        int running = inFlight.incrementAndGet();
        try {
            simulateWork();
            counter(topic, "accepted").increment();
            log.info("Event processed: topic={}, eventId={}, {}, inFlight={}",
                    topic, eventId, describe.apply(data), running);
            return SUCCESS;
        } finally {
            inFlight.decrementAndGet();
        }
    }

    static boolean isPositiveInt(JsonNode node) {
        return node.isIntegralNumber()
                && node.canConvertToInt()
                && node.asInt() > 0;
    }

    private void simulateWork() {
        if (processingDelay.isZero()) {
            return;
        }
        try {
            Thread.sleep(processingDelay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            // Not handled, so let Dapr retry it
            throw new IllegalStateException("Interrupted while processing event", e);
        }
    }

    private Counter counter(String topic, String result) {
        return Counter.builder("employee.events.consumed")
                .description("Employee events received from Kafka")
                .tag("topic", topic)
                .tag("result", result)
                .register(registry);
    }
}
