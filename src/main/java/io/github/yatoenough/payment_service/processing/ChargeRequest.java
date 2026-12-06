package io.github.yatoenough.payment_service.processing;

import java.util.UUID;

/** A charge sent to the processor. The payment id doubles as the processor-side idempotency reference. */
public record ChargeRequest(UUID paymentId, long amount, String currency) {}
