package io.github.yatoenough.payment_service;

import io.github.yatoenough.payment_service.clients.ApiKeys;
import io.github.yatoenough.payment_service.clients.Client;
import io.github.yatoenough.payment_service.clients.ClientsRepository;
import io.github.yatoenough.payment_service.clients.ClientsService;

import java.util.UUID;

/** Creates clients with fresh API keys for integration tests. */
public final class TestClients {

    private TestClients() {}

    /** Creates a client and returns its raw API key. */
    public static String create(ClientsService clients, String name) {
        String key = new ApiKeys().generate();
        clients.create(name, key);
        return key;
    }

    /** Persists a client directly through the repository (for JPA slice tests) and returns its id. */
    public static UUID persist(ClientsRepository clients, String name) {
        String key = new ApiKeys().generate();
        Client client = new Client();
        client.setName(name);
        client.setApiKeyHash(ApiKeys.hash(key));
        client.setApiKeyPrefix(ApiKeys.displayPrefix(key));
        return clients.saveAndFlush(client).getId();
    }

    public static String bearer(String key) {
        return "Bearer " + key;
    }
}
