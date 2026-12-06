package io.github.yatoenough.payment_service.payments.impl;

import io.github.yatoenough.payment_service.idempotency.CachedResponse;
import io.github.yatoenough.payment_service.idempotency.IdempotencyService;
import io.github.yatoenough.payment_service.idempotency.RequestHasher;
import io.github.yatoenough.payment_service.payments.CreatePaymentResult;
import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.dto.PaymentDto;
import io.github.yatoenough.payment_service.payments.exception.PaymentNotFoundException;
import io.github.yatoenough.payment_service.processing.PaymentCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentsServiceImplTest {

    static final UUID CLIENT = UUID.randomUUID();

    @Mock
    PaymentsRepository repository;

    @Mock
    IdempotencyService idempotency;

    @Mock
    ApplicationEventPublisher events;

    final JsonMapper json = JsonMapper.builder().build();
    final RequestHasher hasher = new RequestHasher();

    PaymentsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentsServiceImpl(repository, idempotency, hasher, json, events);
    }

    private static Payment persisted(Payment p) {
        p.setId(UUID.randomUUID());
        p.setCreatedAt(Instant.now());
        p.setUpdatedAt(p.getCreatedAt());
        return p;
    }

    @Test
    void createSavesPendingPaymentAndStoresResponse() {
        when(idempotency.claimOrReplay(eq(CLIENT), eq("k1"), anyString())).thenReturn(Optional.empty());
        when(repository.save(any(Payment.class))).thenAnswer(i -> {
            return persisted(i.getArgument(0));
        });

        CreatePaymentResult result = service.createPayment(CLIENT, "k1", new CreatePaymentDto(1000L, "USD"));

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAmount()).isEqualTo(1000);
        assertThat(saved.getValue().getCurrency()).isEqualTo("USD");
        assertThat(saved.getValue().getClientId()).isEqualTo(CLIENT);
        assertThat(result.status()).isEqualTo(201);
        assertThat(result.replayed()).isFalse();
        assertThat(result.payment().status()).isEqualTo(PaymentStatus.PENDING);
        verify(idempotency).complete(eq(CLIENT), eq("k1"), eq(saved.getValue().getId()), eq(201), anyString());
        verify(events).publishEvent(new PaymentCreatedEvent(saved.getValue().getId()));
    }

    @Test
    void createHashesRequestContents() {
        when(idempotency.claimOrReplay(any(), anyString(), anyString())).thenReturn(Optional.empty());
        when(repository.save(any(Payment.class))).thenAnswer(i -> {
            return persisted(i.getArgument(0));
        });

        service.createPayment(CLIENT, "k1", new CreatePaymentDto(1000L, "USD"));

        verify(idempotency).claimOrReplay(CLIENT, "k1", hasher.hash("POST /payments", 1000L, "USD"));
    }

    @Test
    void replayReturnsCachedPaymentWithoutSaving() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-06T10:00:00Z");
        PaymentDto cached = new PaymentDto(id, 1000, "USD", PaymentStatus.PENDING, null, now, now);
        when(idempotency.claimOrReplay(eq(CLIENT), eq("k1"), anyString()))
                .thenReturn(Optional.of(new CachedResponse(201, json.writeValueAsString(cached))));

        CreatePaymentResult result = service.createPayment(CLIENT, "k1", new CreatePaymentDto(1000L, "USD"));

        assertThat(result.replayed()).isTrue();
        assertThat(result.status()).isEqualTo(201);
        assertThat(result.payment()).isEqualTo(cached);
        verify(repository, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
        verify(idempotency, never()).complete(any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(), any());
    }

    @Test
    void getReturnsPaymentWhenFound() {
        UUID id = UUID.randomUUID();
        Payment payment = new Payment();
        when(repository.findByIdAndClientId(id, CLIENT)).thenReturn(Optional.of(payment));

        assertThat(service.getPaymentById(CLIENT, id)).isSameAs(payment);
    }

    @Test
    void getThrowsWhenMissing() {
        UUID id = UUID.randomUUID();
        when(repository.findByIdAndClientId(id, CLIENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getPaymentById(CLIENT, id)).isInstanceOf(PaymentNotFoundException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listDelegatesToRepositoryWithSpecAndPageable() {
        Payment payment = persisted(new Payment());
        Pageable pageable = PageRequest.of(0, 20);
        when(repository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(payment), pageable, 1));

        Page<Payment> page = service.listPayments(CLIENT, PaymentStatus.PENDING, "USD", pageable);

        assertThat(page.getContent()).containsExactly(payment);
    }
}
