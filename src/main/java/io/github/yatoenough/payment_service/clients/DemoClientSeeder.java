package io.github.yatoenough.payment_service.clients;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates a demo client from configuration on startup, if one is configured and missing. */
@Slf4j
@Component
public class DemoClientSeeder implements ApplicationRunner {

    private final ClientsService clients;
    private final DemoClientProperties properties;

    public DemoClientSeeder(ClientsService clients, DemoClientProperties properties) {
        this.clients = clients;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String apiKey = properties.apiKey();
        if (apiKey == null || apiKey.isBlank() || clients.existsByApiKey(apiKey)) {
            return;
        }
        clients.create(properties.name(), apiKey);
        log.info("Created demo client '{}' with key {}...", properties.name(), ApiKeys.displayPrefix(apiKey));
    }
}
