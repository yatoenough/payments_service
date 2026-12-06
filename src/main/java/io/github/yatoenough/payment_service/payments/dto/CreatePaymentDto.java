package io.github.yatoenough.payment_service.payments.dto;

import io.github.yatoenough.payment_service.payments.validation.Iso4217Currency;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreatePaymentDto(
        @NotNull @Positive Long amount,
        @NotNull @Iso4217Currency String currency
) {}
