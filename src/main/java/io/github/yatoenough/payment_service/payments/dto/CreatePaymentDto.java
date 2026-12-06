package io.github.yatoenough.payment_service.payments.dto;

public record CreatePaymentDto(
        long amount,
        String currency
) {}