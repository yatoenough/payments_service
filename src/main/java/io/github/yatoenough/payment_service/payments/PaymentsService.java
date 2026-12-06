package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;

import java.util.UUID;

public interface PaymentsService {
    Payment createNewPayment(CreatePaymentDto dto);
    Payment getPaymentById(UUID id);
}
