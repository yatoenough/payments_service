package io.github.yatoenough.payment_service.idempotency;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class IdempotencyKeyCleanupJobTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    @Mock
    IdempotencyKeysRepository repository;

    @Test
    void deletesKeysExpiredAsOfNow() {
        new IdempotencyKeyCleanupJob(repository, Clock.fixed(NOW, ZoneOffset.UTC)).cleanUp();

        verify(repository).deleteExpired(NOW);
    }
}
