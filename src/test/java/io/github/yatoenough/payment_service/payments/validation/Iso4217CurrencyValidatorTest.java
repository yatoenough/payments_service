package io.github.yatoenough.payment_service.payments.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class Iso4217CurrencyValidatorTest {

    private final Iso4217CurrencyValidator validator = new Iso4217CurrencyValidator();

    @ParameterizedTest
    @ValueSource(strings = {"USD", "EUR", "JPY"})
    void acceptsRealCurrencies(String code) {
        assertThat(validator.isValid(code, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"usd", "US", "USDD", "XYZ", "", " "})
    void rejectsInvalidCodes(String code) {
        assertThat(validator.isValid(code, null)).isFalse();
    }

    @Test
    void leavesNullToNotNull() {
        assertThat(validator.isValid(null, null)).isTrue();
    }
}
