package io.github.yatoenough.payment_service.idempotency;

import io.github.yatoenough.payment_service.common.DbTimestamps;
import io.github.yatoenough.payment_service.idempotency.exception.IdempotencyKeyReusedException;
import io.github.yatoenough.payment_service.idempotency.exception.IdempotencyRequestInProgressException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Must be called inside the caller's transaction so the key and the business write commit together. */
@Service
public class IdempotencyService {

    private final IdempotencyKeysRepository repository;
    private final IdempotencyProperties properties;
    private final Clock clock;

    public IdempotencyService(IdempotencyKeysRepository repository, IdempotencyProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @return empty if the caller now owns the key and should proceed; the cached response if the
     * same request was already completed.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<CachedResponse> claimOrReplay(UUID clientId, String key, String requestHash) {
        Instant now = DbTimestamps.now(clock);
        if (repository.claim(clientId, key, requestHash, now, now.plus(properties.ttl())) == 1) {
            return Optional.empty();
        }
        IdempotencyKey existing = repository.findById(new IdempotencyKeyId(clientId, key))
                .orElseThrow(() -> new IdempotencyRequestInProgressException(key));
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyKeyReusedException(key);
        }
        if (existing.getResponseStatus() == null) {
            throw new IdempotencyRequestInProgressException(key);
        }
        return Optional.of(new CachedResponse(existing.getResponseStatus(), existing.getResponseBody()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(UUID clientId, String key, UUID paymentId, int status, String body) {
        IdempotencyKey entry = repository.findById(new IdempotencyKeyId(clientId, key))
                .orElseThrow(() -> new IllegalStateException("Idempotency key not claimed: " + key));
        entry.setPaymentId(paymentId);
        entry.setResponseStatus(status);
        entry.setResponseBody(body);
    }
}
