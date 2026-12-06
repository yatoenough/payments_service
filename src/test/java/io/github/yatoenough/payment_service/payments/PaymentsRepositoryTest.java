package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.TestClients;
import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import io.github.yatoenough.payment_service.clients.ClientsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class PaymentsRepositoryTest {

    @Autowired
    PaymentsRepository repository;

    @Autowired
    ClientsRepository clients;

    UUID client;

    @BeforeEach
    void createClient() {
        client = TestClients.persist(clients, "payments-repo-test");
    }

    private Payment payment(long amount) {
        Payment p = new Payment();
        p.setAmount(amount);
        p.setCurrency("USD");
        p.setClientId(client);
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

        var all = repository.findAll(PaymentSpecifications.filter(client, null, null), PageRequest.of(0, 10));
        var succeeded = repository.findAll(PaymentSpecifications.filter(client, PaymentStatus.SUCCEEDED, null), PageRequest.of(0, 10));
        var usdSucceeded = repository.findAll(PaymentSpecifications.filter(client, PaymentStatus.SUCCEEDED, "USD"), PageRequest.of(0, 10));

        assertThat(all.getTotalElements()).isEqualTo(3);
        assertThat(succeeded.getTotalElements()).isEqualTo(2);
        assertThat(usdSucceeded.getContent()).extracting(Payment::getAmount).containsExactly(200L);
    }

    @Test
    void paginates() {
        for (int i = 1; i <= 5; i++) {
            saved(i * 100, "USD", PaymentStatus.PENDING);
        }

        var page = repository.findAll(PaymentSpecifications.filter(client, null, null),
                PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "createdAt")));

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

    @Test
    void findByIdAndClientIdHidesOtherClientsPayments() {
        Payment mine = repository.saveAndFlush(payment(100));
        UUID other = TestClients.persist(clients, "other");

        assertThat(repository.findByIdAndClientId(mine.getId(), client)).isPresent();
        assertThat(repository.findByIdAndClientId(mine.getId(), other)).isEmpty();
    }

    @Test
    void filterIsScopedToClient() {
        saved(100, "USD", PaymentStatus.PENDING);
        UUID other = TestClients.persist(clients, "other");

        var page = repository.findAll(PaymentSpecifications.filter(other, null, null), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isZero();
    }
}
