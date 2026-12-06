package io.github.yatoenough.payment_service.processing;

import java.util.UUID;

/** Published when a new payment is created (never on an idempotent replay). */
public record PaymentCreatedEvent(UUID paymentId) {}
