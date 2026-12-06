package io.github.yatoenough.payment_service.processing;

import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentProcessingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    @Mock
    PaymentsRepository repository;

    @Mock
    PaymentProcessor processor;

    PaymentProcessingService service;

    UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PaymentProcessingService(repository, processor, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Payment payment(PaymentStatus status) {
        Payment p = new Payment();
        p.setId(id);
        p.setAmount(1000);
        p.setCurrency("USD");
        p.setStatus(status);
        return p;
    }

    @Test
    void approvedChargeMarksPaymentSucceeded() {
        when(repository.findById(id)).thenReturn(Optional.of(payment(PaymentStatus.PENDING)));
        when(processor.charge(new ChargeRequest(id, 1000, "USD"))).thenReturn(ProcessorResult.approve());

        service.process(id);

        verify(repository).completeIfPending(id, PaymentStatus.SUCCEEDED, null, NOW);
    }

    @Test
    void declinedChargeMarksPaymentFailedWithReason() {
        when(repository.findById(id)).thenReturn(Optional.of(payment(PaymentStatus.PENDING)));
        when(processor.charge(any())).thenReturn(ProcessorResult.decline("card_declined"));

        service.process(id);

        verify(repository).completeIfPending(id, PaymentStatus.FAILED, "card_declined", NOW);
    }

    @Test
    void alreadyCompletedPaymentIsNotChargedAgain() {
        when(repository.findById(id)).thenReturn(Optional.of(payment(PaymentStatus.SUCCEEDED)));

        service.process(id);

        verifyNoInteractions(processor);
        verify(repository, never()).completeIfPending(any(), any(), any(), any());
    }

    @Test
    void missingPaymentIsIgnored() {
        when(repository.findById(id)).thenReturn(Optional.empty());

        service.process(id);

        verifyNoInteractions(processor);
    }

    @Test
    void processorErrorLeavesPaymentPendingForRecovery() {
        when(repository.findById(id)).thenReturn(Optional.of(payment(PaymentStatus.PENDING)));
        when(processor.charge(any())).thenThrow(new IllegalStateException("timeout"));

        service.process(id);

        verify(repository, never()).completeIfPending(any(), any(), anyString(), any());
        verify(repository, never()).completeIfPending(any(), any(), org.mockito.ArgumentMatchers.isNull(), any());
    }
}
