package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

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

    private Payment saved(long amount, String currency, PaymentStatus status) {
        Payment p = payment(amount);
        p.setCurrency(currency);
        p.setStatus(status);
        return repository.saveAndFlush(p);
    }

    @Test
    void filtersByStatusAndCurrency() {
        saved(100, "USD", PaymentStatus.PENDING);
        saved(200, "USD", PaymentStatus.SUCCEEDED);
        saved(300, "EUR", PaymentStatus.SUCCEEDED);

        var all = repository.findAll(PaymentSpecifications.filter(null, null), PageRequest.of(0, 10));
        var succeeded = repository.findAll(PaymentSpecifications.filter(PaymentStatus.SUCCEEDED, null), PageRequest.of(0, 10));
        var usdSucceeded = repository.findAll(PaymentSpecifications.filter(PaymentStatus.SUCCEEDED, "USD"), PageRequest.of(0, 10));

        assertThat(all.getTotalElements()).isEqualTo(3);
        assertThat(succeeded.getTotalElements()).isEqualTo(2);
        assertThat(usdSucceeded.getContent()).extracting(Payment::getAmount).containsExactly(200L);
    }

    @Test
    void paginates() {
        for (int i = 1; i <= 5; i++) {
            saved(i * 100, "USD", PaymentStatus.PENDING);
        }

        var page = repository.findAll(PaymentSpecifications.filter(null, null),
                PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "createdAt")));

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }
}
