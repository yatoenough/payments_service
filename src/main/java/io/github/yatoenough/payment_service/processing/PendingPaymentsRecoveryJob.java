package io.github.yatoenough.payment_service.processing;

import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Retries payments left in PENDING, for example after a crash between commit and processing. */
@Slf4j
@Component
public class PendingPaymentsRecoveryJob {

    private static final int BATCH_SIZE = 100;

    private final PaymentsRepository repository;
    private final PaymentProcessingService processing;
    private final ProcessorProperties properties;
    private final Clock clock;

    public PendingPaymentsRecoveryJob(PaymentsRepository repository, PaymentProcessingService processing,
                                      ProcessorProperties properties, Clock clock) {
        this.repository = repository;
        this.processing = processing;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${payments.processor.recovery-interval:60s}",
            initialDelayString = "${payments.processor.recovery-interval:60s}")
    public void recover() {
        Instant cutoff = clock.instant().minus(properties.recoveryAfter());
        List<Payment> stale = repository.findByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                PaymentStatus.PENDING, cutoff, Limit.of(BATCH_SIZE));
        if (!stale.isEmpty()) {
            log.info("Recovering {} stale pending payments", stale.size());
        }
        stale.forEach(payment -> processing.process(payment.getId()));
    }
}
