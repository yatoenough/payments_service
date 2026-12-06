package io.github.yatoenough.payment_service.payments.impl;

import io.github.yatoenough.payment_service.idempotency.CachedResponse;
import io.github.yatoenough.payment_service.idempotency.IdempotencyService;
import io.github.yatoenough.payment_service.idempotency.RequestHasher;
import io.github.yatoenough.payment_service.payments.CreatePaymentResult;
import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentSpecifications;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import io.github.yatoenough.payment_service.payments.PaymentsService;
import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.dto.PaymentDto;
import io.github.yatoenough.payment_service.payments.exception.PaymentNotFoundException;
import io.github.yatoenough.payment_service.processing.PaymentCreatedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentsServiceImpl implements PaymentsService {

    private static final String CREATE_OPERATION = "POST /payments";
    private static final int CREATED = 201;

    private final PaymentsRepository paymentsRepository;
    private final IdempotencyService idempotencyService;
    private final RequestHasher requestHasher;
    private final JsonMapper jsonMapper;
    private final ApplicationEventPublisher events;

    public PaymentsServiceImpl(PaymentsRepository paymentsRepository, IdempotencyService idempotencyService,
                               RequestHasher requestHasher, JsonMapper jsonMapper, ApplicationEventPublisher events) {
        this.paymentsRepository = paymentsRepository;
        this.idempotencyService = idempotencyService;
        this.requestHasher = requestHasher;
        this.jsonMapper = jsonMapper;
        this.events = events;
    }

    @Override
    @Transactional
    public CreatePaymentResult createPayment(UUID clientId, String idempotencyKey, CreatePaymentDto dto) {
        String hash = requestHasher.hash(CREATE_OPERATION, dto.amount(), dto.currency());

        Optional<CachedResponse> cached = idempotencyService.claimOrReplay(clientId, idempotencyKey, hash);
        if (cached.isPresent()) {
            PaymentDto replayed = jsonMapper.readValue(cached.get().body(), PaymentDto.class);
            return new CreatePaymentResult(cached.get().status(), replayed, true);
        }

        Payment payment = new Payment();
        payment.setClientId(clientId);
        payment.setAmount(dto.amount());
        payment.setCurrency(dto.currency());
        payment.setStatus(PaymentStatus.PENDING);
        Payment saved = paymentsRepository.save(payment);

        PaymentDto response = PaymentDto.from(saved);
        events.publishEvent(new PaymentCreatedEvent(saved.getId()));
        idempotencyService.complete(clientId, idempotencyKey, saved.getId(), CREATED, jsonMapper.writeValueAsString(response));
        return new CreatePaymentResult(CREATED, response, false);
    }

    @Override
    @Transactional(readOnly = true)
    public Payment getPaymentById(UUID clientId, UUID id) {
        return paymentsRepository.findByIdAndClientId(id, clientId)
                .orElseThrow(() -> new PaymentNotFoundException(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Payment> listPayments(UUID clientId, PaymentStatus status, String currency, Pageable pageable) {
        return paymentsRepository.findAll(PaymentSpecifications.filter(clientId, status, currency), pageable);
    }

}
