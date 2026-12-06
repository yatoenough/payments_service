package io.github.yatoenough.payment_service.clients;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiKeysTest {

    private final ApiKeys apiKeys = new ApiKeys();

    @Test
    void generatedKeysHavePrefixAndEnoughEntropy() {
        String key = apiKeys.generate();

        assertThat(key).startsWith("sk_").matches("sk_[A-Za-z0-9_-]{43}");
    }

    @Test
    void generatedKeysAreUnique() {
        assertThat(apiKeys.generate()).isNotEqualTo(apiKeys.generate());
    }

    @Test
    void hashIsDeterministicSha256Hex() {
        assertThat(ApiKeys.hash("sk_test")).matches("[0-9a-f]{64}").isEqualTo(ApiKeys.hash("sk_test"));
    }

    @Test
    void differentKeysHaveDifferentHashes() {
        assertThat(ApiKeys.hash("sk_a")).isNotEqualTo(ApiKeys.hash("sk_b"));
    }

    @Test
    void displayPrefixIsShortAndSafeToLog() {
        assertThat(ApiKeys.displayPrefix("sk_abcdefghijk")).isEqualTo("sk_abcde");
        assertThat(ApiKeys.displayPrefix("sk_ab")).isEqualTo("sk_ab");
    }
}
