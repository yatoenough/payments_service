package io.github.yatoenough.payment_service.processing;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FakePaymentProcessorTest {

    private static final ChargeRequest REQUEST = new ChargeRequest(UUID.randomUUID(), 1000, "USD");

    private final List<Duration> sleeps = new ArrayList<>();

    private FakePaymentProcessor processor(double failureRate, long minMs, long maxMs, long seed) {
        ProcessorProperties properties = new ProcessorProperties(
                failureRate, Duration.ofMillis(minMs), Duration.ofMillis(maxMs), Duration.ofMinutes(2));
        return new FakePaymentProcessor(properties, new Random(seed), sleeps::add);
    }

    private List<ProcessorResult> charge(FakePaymentProcessor processor, int times) {
        return IntStream.range(0, times).mapToObj(i -> processor.charge(REQUEST)).toList();
    }

    @Test
    void zeroFailureRateAlwaysApproves() {
        assertThat(charge(processor(0.0, 0, 0, 1), 500)).allMatch(ProcessorResult::approved);
    }

    @Test
    void fullFailureRateAlwaysDeclinesWithKnownReason() {
        assertThat(charge(processor(1.0, 0, 0, 1), 500)).allSatisfy(result -> {
            assertThat(result.approved()).isFalse();
            assertThat(result.failureReason()).isIn(FakePaymentProcessor.DECLINE_REASONS);
        });
    }

    @Test
    void approvedResultHasNoFailureReason() {
        assertThat(processor(0.0, 0, 0, 1).charge(REQUEST).failureReason()).isNull();
    }

    @Test
    void failureRateIsRoughlyHonoured() {
        long declined = charge(processor(0.1, 0, 0, 42), 10_000).stream().filter(r -> !r.approved()).count();

        assertThat(declined).isBetween(800L, 1200L);
    }

    @Test
    void latencyStaysWithinBoundsAndVaries() {
        charge(processor(0.0, 100, 1500, 7), 300);

        assertThat(sleeps).hasSize(300)
                .allSatisfy(d -> assertThat(d).isBetween(Duration.ofMillis(100), Duration.ofMillis(1500)));
        assertThat(sleeps.stream().distinct().count()).isGreaterThan(50);
    }

    @Test
    void equalBoundsGiveFixedLatency() {
        charge(processor(0.0, 250, 250, 7), 10);

        assertThat(sleeps).containsOnly(Duration.ofMillis(250));
    }

    @Test
    void sameSeedGivesSameOutcomes() {
        List<ProcessorResult> first = charge(processor(0.5, 0, 0, 99), 50);
        List<ProcessorResult> second = charge(processor(0.5, 0, 0, 99), 50);

        assertThat(first).isEqualTo(second);
    }

    @Test
    void interruptedSleepFailsAndKeepsInterruptFlag() {
        ProcessorProperties properties = new ProcessorProperties(0.0, Duration.ZERO, Duration.ZERO, Duration.ofMinutes(2));
        FakePaymentProcessor interrupted = new FakePaymentProcessor(properties, new Random(1), d -> {
            throw new InterruptedException();
        });

        assertThatThrownBy(() -> interrupted.charge(REQUEST)).isInstanceOf(IllegalStateException.class);
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void propertiesRejectInvalidValues() {
        assertThatThrownBy(() -> new ProcessorProperties(1.5, Duration.ZERO, Duration.ZERO, Duration.ofMinutes(2)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProcessorProperties(0.1, Duration.ofSeconds(2), Duration.ofSeconds(1), Duration.ofMinutes(2)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
