package io.github.yatoenough.payment_service;

import io.github.yatoenough.payment_service.clients.ApiKeys;
import io.github.yatoenough.payment_service.clients.ClientsService;

/** Creates clients with fresh API keys for integration tests. */
public final class TestClients {

    private TestClients() {}

    /** Creates a client and returns its raw API key. */
    public static String create(ClientsService clients, String name) {
        String key = new ApiKeys().generate();
        clients.create(name, key);
        return key;
    }

    public static String bearer(String key) {
        return "Bearer " + key;
    }
}
