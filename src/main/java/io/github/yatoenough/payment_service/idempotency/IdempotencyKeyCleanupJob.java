package io.github.yatoenough.payment_service.idempotency;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/** Periodically purges idempotency keys past their TTL. */
@Component
public class IdempotencyKeyCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyKeyCleanupJob.class);

    private final IdempotencyKeysRepository repository;
    private final Clock clock;

    public IdempotencyKeyCleanupJob(IdempotencyKeysRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Scheduled(cron = "${payments.idempotency.cleanup-cron:0 */15 * * * *}")
    @Transactional
    public void cleanUp() {
        int deleted = repository.deleteExpired(clock.instant());
        if (deleted > 0) {
            log.info("Removed {} expired idempotency keys", deleted);
        }
    }
}
