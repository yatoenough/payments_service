package io.github.yatoenough.payment_service.idempotency;

import io.github.yatoenough.payment_service.idempotency.exception.IdempotencyKeyReusedException;
import io.github.yatoenough.payment_service.idempotency.exception.IdempotencyRequestInProgressException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private static final Duration TTL = Duration.ofHours(24);
    private static final UUID CLIENT = UUID.randomUUID();

    @Mock
    IdempotencyKeysRepository repository;

    IdempotencyService service;

    @BeforeEach
    void setUp() {
        service = new IdempotencyService(repository, new IdempotencyProperties(TTL), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private IdempotencyKey stored(String hash, Integer status, String body) {
        IdempotencyKey k = new IdempotencyKey();
        k.setKey("k1");
        k.setRequestHash(hash);
        k.setResponseStatus(status);
        k.setResponseBody(body);
        return k;
    }

    @Test
    void newKeyIsClaimedWithTtlAndProceeds() {
        when(repository.claim(CLIENT, "k1", "h1", NOW, NOW.plus(TTL))).thenReturn(1);

        assertThat(service.claimOrReplay(CLIENT, "k1", "h1")).isEmpty();
    }

    @Test
    void liveKeyWithSameHashReplaysCachedResponse() {
        when(repository.claim(CLIENT, "k1", "h1", NOW, NOW.plus(TTL))).thenReturn(0);
        when(repository.findById(new IdempotencyKeyId(CLIENT, "k1"))).thenReturn(Optional.of(stored("h1", 201, "{\"a\":1}")));

        assertThat(service.claimOrReplay(CLIENT, "k1", "h1"))
                .contains(new CachedResponse(201, "{\"a\":1}"));
    }

    @Test
    void liveKeyWithDifferentHashIsRejected() {
        when(repository.claim(CLIENT, "k1", "h2", NOW, NOW.plus(TTL))).thenReturn(0);
        when(repository.findById(new IdempotencyKeyId(CLIENT, "k1"))).thenReturn(Optional.of(stored("h1", 201, "{}")));

        assertThatThrownBy(() -> service.claimOrReplay(CLIENT, "k1", "h2"))
                .isInstanceOf(IdempotencyKeyReusedException.class);
    }

    @Test
    void keyWithoutStoredResponseIsInProgress() {
        when(repository.claim(CLIENT, "k1", "h1", NOW, NOW.plus(TTL))).thenReturn(0);
        when(repository.findById(new IdempotencyKeyId(CLIENT, "k1"))).thenReturn(Optional.of(stored("h1", null, null)));

        assertThatThrownBy(() -> service.claimOrReplay(CLIENT, "k1", "h1"))
                .isInstanceOf(IdempotencyRequestInProgressException.class);
    }

    @Test
    void keyVanishingAfterFailedClaimIsInProgress() {
        when(repository.claim(CLIENT, "k1", "h1", NOW, NOW.plus(TTL))).thenReturn(0);
        when(repository.findById(new IdempotencyKeyId(CLIENT, "k1"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.claimOrReplay(CLIENT, "k1", "h1"))
                .isInstanceOf(IdempotencyRequestInProgressException.class);
    }

    @Test
    void completeStoresResponse() {
        IdempotencyKey key = stored("h1", null, null);
        UUID paymentId = UUID.randomUUID();
        when(repository.findById(new IdempotencyKeyId(CLIENT, "k1"))).thenReturn(Optional.of(key));

        service.complete(CLIENT, "k1", paymentId, 201, "{\"id\":1}");

        assertThat(key.getPaymentId()).isEqualTo(paymentId);
        assertThat(key.getResponseStatus()).isEqualTo(201);
        assertThat(key.getResponseBody()).isEqualTo("{\"id\":1}");
    }
}
