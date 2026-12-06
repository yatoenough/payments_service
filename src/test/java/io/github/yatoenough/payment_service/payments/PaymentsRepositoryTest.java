package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class PaymentsRepositoryTest {

    @Autowired
    PaymentsRepository repository;

    private Payment payment(long amount) {
        Payment p = new Payment();
        p.setAmount(amount);
        p.setCurrency("USD");
        return p;
    }

    @Test
    void savesAndLoadsWithDefaults() {
        Payment saved = repository.saveAndFlush(payment(1000));

        Payment found = repository.findById(saved.getId()).orElseThrow();

        assertThat(found.getAmount()).isEqualTo(1000);
        assertThat(found.getCurrency()).isEqualTo("USD");
        assertThat(found.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void databaseRejectsNonPositiveAmount() {
        assertThatThrownBy(() -> repository.saveAndFlush(payment(0)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
