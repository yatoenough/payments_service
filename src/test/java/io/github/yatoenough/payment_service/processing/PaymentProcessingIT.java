package io.github.yatoenough.payment_service.processing;

import io.github.yatoenough.payment_service.TestClients;
import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import io.github.yatoenough.payment_service.clients.ClientsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class PaymentProcessingIT {

    private static final String BODY = "{\"amount\":1000,\"currency\":\"USD\"}";

    abstract static class Base {

        @Autowired
        MockMvc mvc;

        @Autowired
        ClientsService clients;

        @Autowired
        JsonMapper json;

        String apiKey;

        @BeforeEach
        void createClient() {
            apiKey = TestClients.create(clients, "processing-it");
        }

        MvcResult create(String idempotencyKey) throws Exception {
            return mvc.perform(post("/payments")
                            .header(HttpHeaders.AUTHORIZATION, TestClients.bearer(apiKey))
                            .header("Idempotency-Key", idempotencyKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(BODY))
                    .andReturn();
        }

        JsonNode body(MvcResult result) throws Exception {
            return json.readTree(result.getResponse().getContentAsString());
        }

        JsonNode fetch(String location) throws Exception {
            return body(mvc.perform(get(location).header(HttpHeaders.AUTHORIZATION, TestClients.bearer(apiKey))).andReturn());
        }

        JsonNode awaitFinal(String location) {
            return await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(50))
                    .until(() -> fetch(location), node -> !"PENDING".equals(node.get("status").asString()));
        }
    }

    @Nested
    @SpringBootTest(properties = {
            "payments.processor.failure-rate=0",
            "payments.processor.min-latency=0ms",
            "payments.processor.max-latency=20ms"})
    @AutoConfigureMockMvc
    @Import(TestcontainersConfiguration.class)
    class WhenProcessorApproves extends Base {

        @Test
        void createReturnsPendingAndPaymentLaterSucceeds() throws Exception {
            MvcResult created = create("approve-1");

            assertThat(body(created).get("status").asString()).isEqualTo("PENDING");
            JsonNode processed = awaitFinal(created.getResponse().getHeader("Location"));
            assertThat(processed.get("status").asString()).isEqualTo("SUCCEEDED");
            assertThat(processed.get("failureReason").isNull()).isTrue();
        }

        @Test
        void replayAfterProcessingReturnsOriginalSnapshot() throws Exception {
            MvcResult created = create("approve-2");
            awaitFinal(created.getResponse().getHeader("Location"));

            MvcResult replay = create("approve-2");

            assertThat(replay.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");
            assertThat(body(replay).get("status").asString()).isEqualTo("PENDING");
        }
    }

    @Nested
    @SpringBootTest(properties = {
            "payments.processor.failure-rate=1",
            "payments.processor.min-latency=0ms",
            "payments.processor.max-latency=20ms"})
    @AutoConfigureMockMvc
    @Import(TestcontainersConfiguration.class)
    class WhenProcessorDeclines extends Base {

        @Test
        void paymentLaterFailsWithReason() throws Exception {
            MvcResult created = create("decline-1");

            JsonNode processed = awaitFinal(created.getResponse().getHeader("Location"));

            assertThat(processed.get("status").asString()).isEqualTo("FAILED");
            assertThat(processed.get("failureReason").asString())
                    .isIn("card_declined", "insufficient_funds", "processor_unavailable");
        }
    }
}
