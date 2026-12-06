package io.github.yatoenough.payment_service.clients;

import io.github.yatoenough.payment_service.security.AuthenticatedClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ClientsService {

    private final ClientsRepository repository;

    public ClientsService(ClientsRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Client create(String name, String rawKey) {
        Client client = new Client();
        client.setName(name);
        client.setApiKeyHash(ApiKeys.hash(rawKey));
        client.setApiKeyPrefix(ApiKeys.displayPrefix(rawKey));
        client.setActive(true);
        return repository.save(client);
    }

    @Transactional(readOnly = true)
    public Optional<AuthenticatedClient> authenticate(String rawKey) {
        return repository.findByApiKeyHash(ApiKeys.hash(rawKey))
                .filter(Client::isActive)
                .map(c -> new AuthenticatedClient(c.getId(), c.getName()));
    }

    @Transactional(readOnly = true)
    public boolean existsByApiKey(String rawKey) {
        return repository.existsByApiKeyHash(ApiKeys.hash(rawKey));
    }
}
