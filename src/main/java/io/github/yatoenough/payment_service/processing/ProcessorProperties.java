package io.github.yatoenough.payment_service.processing;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("payments.processor")
public record ProcessorProperties(
        @DefaultValue("0.1") double failureRate,
        @DefaultValue("100ms") Duration minLatency,
        @DefaultValue("1500ms") Duration maxLatency,
        @DefaultValue("2m") Duration recoveryAfter
) {

    public ProcessorProperties {
        if (failureRate < 0 || failureRate > 1) {
            throw new IllegalArgumentException("payments.processor.failure-rate must be between 0 and 1");
        }
        if (minLatency.isNegative() || minLatency.compareTo(maxLatency) > 0) {
            throw new IllegalArgumentException("payments.processor.min-latency must be >= 0 and <= max-latency");
        }
    }
}
