package io.github.yatoenough.payment_service.common;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * PostgreSQL stores timestamps with microsecond precision. Truncating before persisting keeps values
 * returned right after a write identical to values read back later (and to cached idempotent replays).
 */
public final class DbTimestamps {

    private DbTimestamps() {}

    public static Instant truncate(Instant instant) {
        return instant.truncatedTo(ChronoUnit.MICROS);
    }

    public static Instant now(Clock clock) {
        return truncate(clock.instant());
    }

    public static Instant now() {
        return now(Clock.systemUTC());
    }
}
