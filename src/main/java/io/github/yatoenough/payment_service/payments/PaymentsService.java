package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface PaymentsService {
    CreatePaymentResult createPayment(String idempotencyKey, CreatePaymentDto dto);
    Payment getPaymentById(UUID id);
    Page<Payment> listPayments(PaymentStatus status, String currency, Pageable pageable);
}
