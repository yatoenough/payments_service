package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface PaymentsService {
    CreatePaymentResult createPayment(UUID clientId, String idempotencyKey, CreatePaymentDto dto);
    Payment getPaymentById(UUID clientId, UUID id);
    Page<Payment> listPayments(UUID clientId, PaymentStatus status, String currency, Pageable pageable);
}
