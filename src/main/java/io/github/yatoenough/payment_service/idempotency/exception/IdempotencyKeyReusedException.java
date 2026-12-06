package io.github.yatoenough.payment_service.idempotency.exception;

import io.github.yatoenough.payment_service.common.error.ApiException;
import io.github.yatoenough.payment_service.common.error.ErrorCode;

public class IdempotencyKeyReusedException extends ApiException {

    public IdempotencyKeyReusedException(String key) {
        super(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                "Idempotency key '" + key + "' was already used with a different request payload");
    }
}
