package io.github.yatoenough.payment_service.processing;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.random.RandomGenerator;

/** Simulates a remote processor: every charge takes a random time and a configurable share is declined. */
@Component
public class FakePaymentProcessor implements PaymentProcessor {

    static final List<String> DECLINE_REASONS = List.of("card_declined", "insufficient_funds", "processor_unavailable");

    private final ProcessorProperties properties;
    private final RandomGenerator random;
    private final Sleeper sleeper;

    @Autowired
    public FakePaymentProcessor(ProcessorProperties properties) {
        this(properties, new Random(), duration -> Thread.sleep(duration));
    }

    FakePaymentProcessor(ProcessorProperties properties, RandomGenerator random, Sleeper sleeper) {
        this.properties = properties;
        this.random = random;
        this.sleeper = sleeper;
    }

    @Override
    public ProcessorResult charge(ChargeRequest request) {
        simulateLatency();
        if (random.nextDouble() < properties.failureRate()) {
            return ProcessorResult.decline(DECLINE_REASONS.get(random.nextInt(DECLINE_REASONS.size())));
        }
        return ProcessorResult.approve();
    }

    private void simulateLatency() {
        long min = properties.minLatency().toMillis();
        long max = properties.maxLatency().toMillis();
        long latency = min == max ? min : random.nextLong(min, max + 1);
        try {
            sleeper.sleep(Duration.ofMillis(latency));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the processor", e);
        }
    }
}
