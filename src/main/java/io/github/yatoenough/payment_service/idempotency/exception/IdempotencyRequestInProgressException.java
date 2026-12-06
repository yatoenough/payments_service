package io.github.yatoenough.payment_service.idempotency.exception;

import io.github.yatoenough.payment_service.common.error.ApiException;
import io.github.yatoenough.payment_service.common.error.ErrorCode;

public class IdempotencyRequestInProgressException extends ApiException {

    public IdempotencyRequestInProgressException(String key) {
        super(ErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS,
                "A request with idempotency key '" + key + "' is still being processed");
    }
}
