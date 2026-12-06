package io.github.yatoenough.payment_service.idempotency;

import io.github.yatoenough.payment_service.TestClients;
import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import io.github.yatoenough.payment_service.clients.ClientsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class IdempotencyKeysRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-12-06T10:00:00Z");

    @Autowired
    IdempotencyKeysRepository repository;

    @Autowired
    ClientsRepository clients;

    UUID client;

    @BeforeEach
    void createClient() {
        client = TestClients.persist(clients, "repo-test");
    }

    @Test
    void sameKeyIsIndependentPerClient() {
        UUID other = TestClients.persist(clients, "other");

        assertThat(repository.claim(client, "shared", "h1", T0, T0.plusSeconds(3600))).isEqualTo(1);
        assertThat(repository.claim(other, "shared", "h2", T0, T0.plusSeconds(3600))).isEqualTo(1);
    }

    @Test
    void firstClaimWinsAndDuplicateIsRejected() {
        assertThat(repository.claim(client, "k1", "h1", T0, T0.plusSeconds(3600))).isEqualTo(1);
        assertThat(repository.claim(client, "k1", "h1", T0.plusSeconds(10), T0.plusSeconds(3610))).isEqualTo(0);
    }

    @Test
    void claimedRowHasNoResponseYet() {
        repository.claim(client, "k1", "h1", T0, T0.plusSeconds(3600));

        IdempotencyKey key = repository.findById(new IdempotencyKeyId(client, "k1")).orElseThrow();

        assertThat(key.getRequestHash()).isEqualTo("h1");
        assertThat(key.getResponseStatus()).isNull();
        assertThat(key.getExpiresAt()).isEqualTo(T0.plusSeconds(3600));
    }

    @Test
    void expiredKeyCanBeTakenOver() {
        repository.claim(client, "k1", "old", T0, T0.plusSeconds(3600));

        int claimed = repository.claim(client, "k1", "new", T0.plusSeconds(7200), T0.plusSeconds(10800));

        assertThat(claimed).isEqualTo(1);
        assertThat(repository.findById(new IdempotencyKeyId(client, "k1")).orElseThrow().getRequestHash()).isEqualTo("new");
    }

    @Test
    void deleteExpiredRemovesOnlyExpiredRows() {
        repository.claim(client, "old", "h", T0, T0.plusSeconds(60));
        repository.claim(client, "live", "h", T0, T0.plusSeconds(7200));

        int deleted = repository.deleteExpired(T0.plusSeconds(3600));

        assertThat(deleted).isEqualTo(1);
        assertThat(repository.findById(new IdempotencyKeyId(client, "old"))).isEmpty();
        assertThat(repository.findById(new IdempotencyKeyId(client, "live"))).isPresent();
    }
}
