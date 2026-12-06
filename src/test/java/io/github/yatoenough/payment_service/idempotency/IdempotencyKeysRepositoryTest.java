package io.github.yatoenough.payment_service.idempotency;

import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class IdempotencyKeysRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-12-06T10:00:00Z");

    @Autowired
    IdempotencyKeysRepository repository;

    @Test
    void firstClaimWinsAndDuplicateIsRejected() {
        assertThat(repository.claim("k1", "h1", T0, T0.plusSeconds(3600))).isEqualTo(1);
        assertThat(repository.claim("k1", "h1", T0.plusSeconds(10), T0.plusSeconds(3610))).isEqualTo(0);
    }

    @Test
    void claimedRowHasNoResponseYet() {
        repository.claim("k1", "h1", T0, T0.plusSeconds(3600));

        IdempotencyKey key = repository.findById("k1").orElseThrow();

        assertThat(key.getRequestHash()).isEqualTo("h1");
        assertThat(key.getResponseStatus()).isNull();
        assertThat(key.getExpiresAt()).isEqualTo(T0.plusSeconds(3600));
    }

    @Test
    void expiredKeyCanBeTakenOver() {
        repository.claim("k1", "old", T0, T0.plusSeconds(3600));

        int claimed = repository.claim("k1", "new", T0.plusSeconds(7200), T0.plusSeconds(10800));

        assertThat(claimed).isEqualTo(1);
        assertThat(repository.findById("k1").orElseThrow().getRequestHash()).isEqualTo("new");
    }

    @Test
    void deleteExpiredRemovesOnlyExpiredRows() {
        repository.claim("old", "h", T0, T0.plusSeconds(60));
        repository.claim("live", "h", T0, T0.plusSeconds(7200));

        int deleted = repository.deleteExpired(T0.plusSeconds(3600));

        assertThat(deleted).isEqualTo(1);
        assertThat(repository.findById("old")).isEmpty();
        assertThat(repository.findById("live")).isPresent();
    }
}
