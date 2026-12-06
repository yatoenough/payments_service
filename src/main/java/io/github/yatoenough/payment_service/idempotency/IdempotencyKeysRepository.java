package io.github.yatoenough.payment_service.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface IdempotencyKeysRepository extends JpaRepository<IdempotencyKey, String> {

    /**
     * Atomically claims a key. Returns 1 if the key was new or had expired (and is now ours),
     * 0 if a live key already exists. Concurrent claims of the same key block on the unique index
     * until the first transaction finishes.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO idempotency_keys (key, request_hash, created_at, expires_at)
            VALUES (:key, :hash, :now, :expiresAt)
            ON CONFLICT (key) DO UPDATE SET
                request_hash = EXCLUDED.request_hash,
                payment_id = NULL,
                response_status = NULL,
                response_body = NULL,
                created_at = EXCLUDED.created_at,
                expires_at = EXCLUDED.expires_at
            WHERE idempotency_keys.expires_at < :now
            """)
    int claim(@Param("key") String key, @Param("hash") String hash,
              @Param("now") Instant now, @Param("expiresAt") Instant expiresAt);

    @Modifying
    @Query("delete from IdempotencyKey k where k.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
