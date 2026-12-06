package io.github.yatoenough.payment_service.clients;

import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"DEMO_API_KEY=sk_demo_seeder_it", "DEMO_CLIENT_NAME=seeded"})
@Import(TestcontainersConfiguration.class)
class DemoClientSeederIT {

    @Autowired
    ClientsService clients;

    @Test
    void demoClientFromEnvironmentCanAuthenticate() {
        assertThat(clients.authenticate("sk_demo_seeder_it"))
                .hasValueSatisfying(c -> assertThat(c.name()).isEqualTo("seeded"));
    }
}
