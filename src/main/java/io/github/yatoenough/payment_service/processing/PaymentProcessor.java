package io.github.yatoenough.payment_service.processing;

/** An external payment processor (card network, PSP, ...). */
public interface PaymentProcessor {

    ProcessorResult charge(ChargeRequest request);
}
