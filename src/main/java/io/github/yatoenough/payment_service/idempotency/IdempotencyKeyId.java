package io.github.yatoenough.payment_service.idempotency;

import java.io.Serializable;
import java.util.UUID;

/** Composite primary key: idempotency keys are unique per client. */
public record IdempotencyKeyId(UUID clientId, String key) implements Serializable {}
