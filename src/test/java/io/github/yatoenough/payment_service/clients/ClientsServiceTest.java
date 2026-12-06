package io.github.yatoenough.payment_service.clients;

import io.github.yatoenough.payment_service.security.AuthenticatedClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientsServiceTest {

    @Mock
    ClientsRepository repository;

    @InjectMocks
    ClientsService service;

    private Client client(boolean active) {
        Client c = new Client();
        c.setId(UUID.randomUUID());
        c.setName("acme");
        c.setActive(active);
        return c;
    }

    @Test
    void createStoresOnlyHashAndPrefix() {
        when(repository.save(any(Client.class))).thenAnswer(i -> i.getArgument(0));

        service.create("acme", "sk_secretvalue");

        ArgumentCaptor<Client> saved = ArgumentCaptor.forClass(Client.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("acme");
        assertThat(saved.getValue().getApiKeyHash()).isEqualTo(ApiKeys.hash("sk_secretvalue"));
        assertThat(saved.getValue().getApiKeyPrefix()).isEqualTo("sk_secre");
        assertThat(saved.getValue().isActive()).isTrue();
    }

    @Test
    void authenticateResolvesActiveClient() {
        Client c = client(true);
        when(repository.findByApiKeyHash(ApiKeys.hash("sk_good"))).thenReturn(Optional.of(c));

        assertThat(service.authenticate("sk_good")).contains(new AuthenticatedClient(c.getId(), "acme"));
    }

    @Test
    void authenticateRejectsInactiveClient() {
        when(repository.findByApiKeyHash(ApiKeys.hash("sk_old"))).thenReturn(Optional.of(client(false)));

        assertThat(service.authenticate("sk_old")).isEmpty();
    }

    @Test
    void authenticateRejectsUnknownKey() {
        when(repository.findByApiKeyHash(ApiKeys.hash("sk_nope"))).thenReturn(Optional.empty());

        assertThat(service.authenticate("sk_nope")).isEmpty();
    }

    @Test
    void existsByApiKeyChecksHash() {
        when(repository.existsByApiKeyHash(ApiKeys.hash("sk_x"))).thenReturn(true);

        assertThat(service.existsByApiKey("sk_x")).isTrue();
    }
}
