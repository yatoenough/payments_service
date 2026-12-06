package io.github.yatoenough.payment_service.processing;

import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PendingPaymentsRecoveryJobTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    @Mock
    PaymentsRepository repository;

    @Mock
    PaymentProcessingService processing;

    @Test
    void reprocessesPendingPaymentsOlderThanThreshold() {
        Payment stale = new Payment();
        stale.setId(UUID.randomUUID());
        ProcessorProperties properties = new ProcessorProperties(0.1, Duration.ZERO, Duration.ZERO, Duration.ofMinutes(2));
        when(repository.findByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                PaymentStatus.PENDING, NOW.minus(Duration.ofMinutes(2)), Limit.of(100)))
                .thenReturn(List.of(stale));

        new PendingPaymentsRecoveryJob(repository, processing, properties, Clock.fixed(NOW, ZoneOffset.UTC)).recover();

        verify(processing).process(stale.getId());
    }
}
