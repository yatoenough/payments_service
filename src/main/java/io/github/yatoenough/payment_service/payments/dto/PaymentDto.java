package io.github.yatoenough.payment_service.payments.dto;

import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;

import java.time.Instant;
import java.util.UUID;


public record PaymentDto(
        UUID id,
        long amount,
        String currency,
        PaymentStatus status,
        Instant createdAt,
        Instant updatedAt
) {

    public static PaymentDto from(Payment payment) {
        return new PaymentDto(
                payment.getId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }

    public Payment toEntity() {
        Payment payment = new Payment();
        payment.setAmount(amount);
        payment.setCurrency(currency);
        return payment;
    }
}
