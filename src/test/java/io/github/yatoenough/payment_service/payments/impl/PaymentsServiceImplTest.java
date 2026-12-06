package io.github.yatoenough.payment_service.payments.impl;

import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.exception.PaymentNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentsServiceImplTest {

    @Mock
    PaymentsRepository repository;

    @InjectMocks
    PaymentsServiceImpl service;

    @Test
    void createSavesPendingPaymentWithGivenFields() {
        when(repository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        Payment result = service.createNewPayment(new CreatePaymentDto(1000L, "USD"));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getAmount()).isEqualTo(1000);
        assertThat(captor.getValue().getCurrency()).isEqualTo("USD");
        assertThat(result.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void getReturnsPaymentWhenFound() {
        UUID id = UUID.randomUUID();
        Payment payment = new Payment();
        when(repository.findById(id)).thenReturn(Optional.of(payment));

        assertThat(service.getPaymentById(id)).isSameAs(payment);
    }

    @Test
    void getThrowsWhenMissing() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getPaymentById(id)).isInstanceOf(PaymentNotFoundException.class);
    }
}
