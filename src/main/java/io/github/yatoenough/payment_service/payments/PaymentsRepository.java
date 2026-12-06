package io.github.yatoenough.payment_service.payments;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentsRepository extends JpaRepository<Payment, UUID>, JpaSpecificationExecutor<Payment> {

    Optional<Payment> findByIdAndClientId(UUID id, UUID clientId);

    List<Payment> findByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(PaymentStatus status, Instant cutoff, Limit limit);

    /** Moves a payment out of PENDING. Returns 0 if it was already completed, so a final status is never overwritten. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Payment p
            set p.status = :status, p.failureReason = :failureReason, p.updatedAt = :now
            where p.id = :id and p.status = io.github.yatoenough.payment_service.payments.PaymentStatus.PENDING
            """)
    int completeIfPending(@Param("id") UUID id, @Param("status") PaymentStatus status,
                          @Param("failureReason") String failureReason, @Param("now") Instant now);
}
