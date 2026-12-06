package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;

import java.util.UUID;

public interface PaymentsService {
    CreatePaymentResult createPayment(String idempotencyKey, CreatePaymentDto dto);
    Payment getPaymentById(UUID id);
}
