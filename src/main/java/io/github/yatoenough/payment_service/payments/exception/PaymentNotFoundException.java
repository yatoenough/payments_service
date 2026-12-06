package io.github.yatoenough.payment_service.payments.exception;

import io.github.yatoenough.payment_service.common.error.ApiException;
import io.github.yatoenough.payment_service.common.error.ErrorCode;

import java.util.UUID;

public class PaymentNotFoundException extends ApiException {

    public PaymentNotFoundException(UUID id) {
        super(ErrorCode.NOT_FOUND, "Payment not found: " + id);
    }
}
