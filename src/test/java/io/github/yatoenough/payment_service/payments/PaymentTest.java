package io.github.yatoenough.payment_service.payments;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentTest {

    @Test
    void onCreateGeneratesIdAndPendingStatusAndTimestamps() {
        Payment payment = new Payment();

        payment.onCreate();

        assertThat(payment.getId()).isNotNull();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getCreatedAt()).isNotNull().isEqualTo(payment.getUpdatedAt());
    }

    @Test
    void onCreateKeepsPresetIdAndStatus() {
        Payment payment = new Payment();
        UUID id = UUID.randomUUID();
        payment.setId(id);
        payment.setStatus(PaymentStatus.FAILED);

        payment.onCreate();

        assertThat(payment.getId()).isEqualTo(id);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void onUpdateMovesUpdatedAtButNotCreatedAt() throws InterruptedException {
        Payment payment = new Payment();
        payment.onCreate();
        var created = payment.getCreatedAt();
        Thread.sleep(5);

        payment.onUpdate();

        assertThat(payment.getCreatedAt()).isEqualTo(created);
        assertThat(payment.getUpdatedAt()).isAfter(created);
    }
}
