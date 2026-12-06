package io.github.yatoenough.payment_service.payments;

import org.springframework.data.jpa.domain.Specification;

import java.util.UUID;

public final class PaymentSpecifications {

    private PaymentSpecifications() {}

    /** Payments of one client, optionally filtered by status and currency (null filters are ignored). */
    public static Specification<Payment> filter(UUID clientId, PaymentStatus status, String currency) {
        return (root, query, cb) -> {
            var predicate = cb.equal(root.get("clientId"), clientId);
            if (status != null) {
                predicate = cb.and(predicate, cb.equal(root.get("status"), status));
            }
            if (currency != null) {
                predicate = cb.and(predicate, cb.equal(root.get("currency"), currency));
            }
            return predicate;
        };
    }
}
