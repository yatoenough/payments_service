package io.github.yatoenough.payment_service.processing;

import io.github.yatoenough.payment_service.common.DbTimestamps;
import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Charges a pending payment and records the outcome. The processor call happens outside any
 * database transaction, so slow processors do not hold connections or locks.
 */
@Slf4j
@Service
public class PaymentProcessingService {

    private final PaymentsRepository repository;
    private final PaymentProcessor processor;
    private final Clock clock;

    public PaymentProcessingService(PaymentsRepository repository, PaymentProcessor processor, Clock clock) {
        this.repository = repository;
        this.processor = processor;
        this.clock = clock;
    }

    public void process(UUID paymentId) {
        Optional<Payment> found = repository.findById(paymentId);
        if (found.isEmpty() || found.get().getStatus() != PaymentStatus.PENDING) {
            log.debug("Payment {} is not pending, skipping", paymentId);
            return;
        }
        Payment payment = found.get();

        ProcessorResult result;
        try {
            result = processor.charge(new ChargeRequest(payment.getId(), payment.getAmount(), payment.getCurrency()));
        } catch (RuntimeException e) {
            log.warn("Processor failed for payment {}, leaving it pending for recovery", paymentId, e);
            return;
        }

        PaymentStatus status = result.approved() ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED;
        int updated = repository.completeIfPending(paymentId, status, result.failureReason(), DbTimestamps.now(clock));
        if (updated == 0) {
            log.info("Payment {} was completed concurrently, discarding result {}", paymentId, status);
        } else {
            log.info("Payment {} {}{}", paymentId, status,
                    result.failureReason() == null ? "" : " (" + result.failureReason() + ")");
        }
    }
}
