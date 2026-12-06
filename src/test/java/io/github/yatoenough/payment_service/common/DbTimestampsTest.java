package io.github.yatoenough.payment_service.common;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class DbTimestampsTest {

    @Test
    void truncatesToMicrosecondsLikePostgres() {
        assertThat(DbTimestamps.truncate(Instant.parse("2026-12-06T10:00:00.123456789Z")))
                .isEqualTo(Instant.parse("2026-12-06T10:00:00.123456Z"));
    }

    @Test
    void nowUsesClockAndTruncates() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-06T10:00:00.999999999Z"), ZoneOffset.UTC);

        assertThat(DbTimestamps.now(clock)).isEqualTo(Instant.parse("2026-12-06T10:00:00.999999Z"));
    }
}
