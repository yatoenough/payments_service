package io.github.yatoenough.payment_service.payments.impl;

import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentStatus;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import io.github.yatoenough.payment_service.payments.PaymentsService;
import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.exception.PaymentNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentsServiceImpl implements PaymentsService {
    private final PaymentsRepository paymentsRepository;

    @Autowired
    public PaymentsServiceImpl(PaymentsRepository paymentsRepository) {
        this.paymentsRepository = paymentsRepository;
    }

    @Override
    @Transactional
    public Payment createNewPayment(CreatePaymentDto dto) {
        Payment payment = new Payment();

        payment.setAmount(dto.amount());
        payment.setCurrency(dto.currency());
        payment.setStatus(PaymentStatus.PENDING);

        return this.paymentsRepository.save(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public Payment getPaymentById(UUID id) {
        return this.paymentsRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));
    }

}
