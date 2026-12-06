package io.github.yatoenough.payment_service.payments.dto;

import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentDtoTest {

    @Test
    void fromMapsAllFields() {
        Payment payment = new Payment();
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        payment.setId(id);
        payment.setAmount(500);
        payment.setCurrency("USD");
        payment.setStatus(PaymentStatus.SUCCEEDED);
        payment.setCreatedAt(now);
        payment.setUpdatedAt(now);

        PaymentDto dto = PaymentDto.from(payment);

        assertThat(dto).isEqualTo(new PaymentDto(id, 500, "USD", PaymentStatus.SUCCEEDED, null, now, now));
    }

    @Test
    void toEntityMapsAmountAndCurrencyOnly() {
        PaymentDto dto = new PaymentDto(UUID.randomUUID(), 700, "EUR", PaymentStatus.FAILED, "card_declined", Instant.now(), Instant.now());

        Payment payment = dto.toEntity();

        assertThat(payment.getAmount()).isEqualTo(700);
        assertThat(payment.getCurrency()).isEqualTo("EUR");
        assertThat(payment.getId()).isNull();
        assertThat(payment.getStatus()).isNull();
    }

    @Test
    void fromIncludesFailureReason() {
        Payment payment = new Payment();
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason("insufficient_funds");

        assertThat(PaymentDto.from(payment).failureReason()).isEqualTo("insufficient_funds");
    }
}
