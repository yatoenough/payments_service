package io.github.yatoenough.payment_service.processing;

import io.github.yatoenough.payment_service.common.config.AsyncConfig;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Starts processing only after the creating transaction commits, so the worker always sees the
 * payment row and a rolled-back create is never charged.
 */
@Component
public class PaymentProcessingListener {

    private final PaymentProcessingService processing;

    public PaymentProcessingListener(PaymentProcessingService processing) {
        this.processing = processing;
    }

    @Async(AsyncConfig.PAYMENT_PROCESSING_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPaymentCreated(PaymentCreatedEvent event) {
        processing.process(event.paymentId());
    }
}
