package io.github.yatoenough.payment_service.idempotency;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RequestHasherTest {

    private final RequestHasher hasher = new RequestHasher();

    @Test
    void sameInputGivesSameHash() {
        assertThat(hasher.hash("POST /payments", 100L, "USD"))
                .isEqualTo(hasher.hash("POST /payments", 100L, "USD"));
    }

    @Test
    void producesSha256Hex() {
        assertThat(hasher.hash("POST /payments", 100L, "USD")).matches("[0-9a-f]{64}");
    }

    @Test
    void differentFieldsGiveDifferentHashes() {
        String base = hasher.hash("POST /payments", 100L, "USD");
        assertThat(hasher.hash("POST /payments", 101L, "USD")).isNotEqualTo(base);
        assertThat(hasher.hash("POST /payments", 100L, "EUR")).isNotEqualTo(base);
        assertThat(hasher.hash("POST /other", 100L, "USD")).isNotEqualTo(base);
    }

    @Test
    void fieldBoundariesAreUnambiguous() {
        assertThat(hasher.hash("op", "ab", "c")).isNotEqualTo(hasher.hash("op", "a", "bc"));
    }
}
