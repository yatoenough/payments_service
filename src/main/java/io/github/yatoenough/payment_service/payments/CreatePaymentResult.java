package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.PaymentDto;

public record CreatePaymentResult(int status, PaymentDto payment, boolean replayed) {}
