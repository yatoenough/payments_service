package io.github.yatoenough.payment_service.payments;

import org.springframework.data.jpa.domain.Specification;

public final class PaymentSpecifications {

    private PaymentSpecifications() {}

    /** Builds an AND filter; null arguments are ignored. */
    public static Specification<Payment> filter(PaymentStatus status, String currency) {
        return (root, query, cb) -> {
            var predicate = cb.conjunction();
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
