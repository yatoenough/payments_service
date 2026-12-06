package io.github.yatoenough.payment_service;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies that migrations upgrade a database that already contains data. */
@Testcontainers
class MigrationsIT {

    private static final String LEGACY_CLIENT = "00000000-0000-0000-0000-000000000000";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    private Flyway flyway(String target) {
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        return Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .target(target)
                .load();
    }

    @Test
    void existingPaymentsAreAssignedToLegacyClient() {
        Flyway beforeClients = flyway("2");
        beforeClients.migrate();
        JdbcTemplate jdbc = new JdbcTemplate(beforeClients.getConfiguration().getDataSource());
        jdbc.update("insert into payments (id, amount, currency, status) "
                + "values ('aaaaaaaa-0000-0000-0000-000000000001', 100, 'USD', 'PENDING')");
        jdbc.update("insert into idempotency_keys (key, request_hash, expires_at) values ('k1', 'h', now())");

        flyway("latest").migrate();

        assertThat(jdbc.queryForObject("select client_id::text from payments", String.class)).isEqualTo(LEGACY_CLIENT);
        assertThat(jdbc.queryForObject("select active from clients where id = ?::uuid", Boolean.class, LEGACY_CLIENT)).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from idempotency_keys", Integer.class)).isZero();
    }
}
