package io.github.yatoenough.payment_service.clients;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemoClientSeederTest {

    @Mock
    ClientsService clients;

    @Test
    void createsDemoClientWhenKeyConfiguredAndMissing() {
        when(clients.existsByApiKey("sk_demo")).thenReturn(false);

        new DemoClientSeeder(clients, new DemoClientProperties("demo", "sk_demo")).run(null);

        verify(clients).create("demo", "sk_demo");
    }

    @Test
    void skipsWhenClientAlreadyExists() {
        when(clients.existsByApiKey("sk_demo")).thenReturn(true);

        new DemoClientSeeder(clients, new DemoClientProperties("demo", "sk_demo")).run(null);

        verify(clients, never()).create(any(), any());
    }

    @Test
    void skipsWhenNoKeyConfigured() {
        new DemoClientSeeder(clients, new DemoClientProperties("demo", null)).run(null);
        new DemoClientSeeder(clients, new DemoClientProperties("demo", " ")).run(null);

        verify(clients, never()).existsByApiKey(any());
        verify(clients, never()).create(any(), any());
    }
}
