package io.github.yatoenough.payment_service.idempotency;

import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class IdempotencyKeyCleanupJobIT {

    @Autowired
    IdempotencyKeyCleanupJob job;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void removesOnlyExpiredKeys() {
        jdbc.update("delete from idempotency_keys");
        jdbc.update("insert into idempotency_keys (client_id, key, request_hash, expires_at) "
                + "values ('00000000-0000-0000-0000-000000000000', 'old', 'h', now() - interval '1 minute')");
        jdbc.update("insert into idempotency_keys (client_id, key, request_hash, expires_at) "
                + "values ('00000000-0000-0000-0000-000000000000', 'live', 'h', now() + interval '1 hour')");

        job.cleanUp();

        assertThat(jdbc.queryForList("select key from idempotency_keys", String.class)).containsExactly("live");
    }
}
