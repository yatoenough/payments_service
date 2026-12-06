package io.github.yatoenough.payment_service.idempotency;

import io.github.yatoenough.payment_service.TestClients;
import io.github.yatoenough.payment_service.TestcontainersConfiguration;
import io.github.yatoenough.payment_service.clients.ClientsService;
import io.github.yatoenough.payment_service.payments.Payment;
import io.github.yatoenough.payment_service.payments.PaymentsRepository;
import io.github.yatoenough.payment_service.processing.PaymentProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class IdempotentPaymentsIT {

    private static final String BODY = "{\"amount\":1000,\"currency\":\"USD\"}";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoSpyBean
    PaymentsRepository paymentsRepository;

    @MockitoSpyBean
    PaymentProcessor processor;

    @Autowired
    ClientsService clients;

    String apiKey;

    @BeforeEach
    void clean() {
        jdbc.update("delete from idempotency_keys");
        jdbc.update("delete from payments");
        apiKey = TestClients.create(clients, "idempotency-it");
    }

    private MvcResult create(String key, String body) throws Exception {
        return createAs(apiKey, key, body);
    }

    private MvcResult createAs(String clientKey, String key, String body) throws Exception {
        return mvc.perform(post("/payments")
                        .header(HttpHeaders.AUTHORIZATION, TestClients.bearer(clientKey))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    void replayReturnsIdenticalResponseAndCreatesOnePayment() throws Exception {
        MvcResult first = create("k1", BODY);
        MvcResult second = create("k1", BODY);

        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        assertThat(first.getResponse().getHeader("Idempotent-Replayed")).isNull();
        assertThat(second.getResponse().getStatus()).isEqualTo(201);
        assertThat(second.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");
        assertThat(second.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
        assertThat(second.getResponse().getHeader("Location")).isEqualTo(first.getResponse().getHeader("Location"));
        assertThat(count("payments")).isEqualTo(1);
    }

    @Test
    void reformattedBodyWithSameValuesStillReplays() throws Exception {
        create("k1", BODY);

        MvcResult second = create("k1", "{ \"currency\": \"USD\",\n \"amount\": 1000 }");

        assertThat(second.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");
        assertThat(count("payments")).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentPayloadIsRejected() throws Exception {
        create("k1", BODY);

        mvc.perform(post("/payments")
                        .header(HttpHeaders.AUTHORIZATION, TestClients.bearer(apiKey))
                        .header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":2000,\"currency\":\"USD\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(count("payments")).isEqualTo(1);
    }

    @Test
    void differentKeysCreateSeparatePayments() throws Exception {
        create("k1", BODY);
        create("k2", BODY);

        assertThat(count("payments")).isEqualTo(2);
    }

    @Test
    void validationFailureDoesNotConsumeTheKey() throws Exception {
        MvcResult bad = create("k1", "{\"amount\":-1,\"currency\":\"USD\"}");
        MvcResult good = create("k1", BODY);

        assertThat(bad.getResponse().getStatus()).isEqualTo(400);
        assertThat(good.getResponse().getStatus()).isEqualTo(201);
        assertThat(good.getResponse().getHeader("Idempotent-Replayed")).isNull();
    }

    @Test
    void failedCreationLeavesNoKeyBehindSoClientCanRetry() throws Exception {
        doThrow(new IllegalStateException("boom")).when(paymentsRepository).save(any(Payment.class));

        MvcResult failed = create("k1", BODY);

        assertThat(failed.getResponse().getStatus()).isEqualTo(500);
        assertThat(count("idempotency_keys")).isZero();
        assertThat(count("payments")).isZero();
    }

    @Test
    void expiredKeyIsTreatedAsNewRequest() throws Exception {
        MvcResult first = create("k1", BODY);
        jdbc.update("update idempotency_keys set expires_at = now() - interval '1 hour'");

        MvcResult second = create("k1", "{\"amount\":2000,\"currency\":\"EUR\"}");

        assertThat(second.getResponse().getStatus()).isEqualTo(201);
        assertThat(second.getResponse().getHeader("Idempotent-Replayed")).isNull();
        assertThat(second.getResponse().getContentAsString()).isNotEqualTo(first.getResponse().getContentAsString());
        assertThat(count("payments")).isEqualTo(2);
        assertThat(count("idempotency_keys")).isEqualTo(1);
    }

    @Test
    void sameKeyFromDifferentClientsCreatesSeparatePayments() throws Exception {
        String otherKey = TestClients.create(clients, "other-client");

        MvcResult mine = createAs(apiKey, "shared-key", BODY);
        MvcResult theirs = createAs(otherKey, "shared-key", "{\"amount\":5,\"currency\":\"EUR\"}");

        assertThat(mine.getResponse().getStatus()).isEqualTo(201);
        assertThat(theirs.getResponse().getStatus()).isEqualTo(201);
        assertThat(theirs.getResponse().getHeader("Idempotent-Replayed")).isNull();
        assertThat(count("payments")).isEqualTo(2);
    }

    @Test
    void clientCannotReadAnotherClientsPayment() throws Exception {
        String otherKey = TestClients.create(clients, "other-client");
        String location = create("k1", BODY).getResponse().getHeader("Location");

        mvc.perform(get(location).header(HttpHeaders.AUTHORIZATION, TestClients.bearer(otherKey)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        mvc.perform(get(location).header(HttpHeaders.AUTHORIZATION, TestClients.bearer(apiKey)))
                .andExpect(status().isOk());
    }

    @Test
    void listShowsOnlyOwnPayments() throws Exception {
        String otherKey = TestClients.create(clients, "other-client");
        create("k1", BODY);
        create("k2", BODY);
        createAs(otherKey, "k3", BODY);

        mvc.perform(get("/payments").header(HttpHeaders.AUTHORIZATION, TestClients.bearer(apiKey)))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/payments").header(HttpHeaders.AUTHORIZATION, TestClients.bearer(otherKey)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void concurrentDuplicatesCreateExactlyOnePayment() throws Exception {
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return create("race", BODY);
            }));
        }
        ready.await();
        go.countDown();

        Set<String> bodies = new HashSet<>();
        long replays = 0;
        for (Future<MvcResult> f : futures) {
            MvcResult r = f.get(30, TimeUnit.SECONDS);
            assertThat(r.getResponse().getStatus()).isEqualTo(201);
            bodies.add(r.getResponse().getContentAsString());
            if ("true".equals(r.getResponse().getHeader("Idempotent-Replayed"))) {
                replays++;
            }
        }
        pool.shutdownNow();

        assertThat(bodies).hasSize(1);
        assertThat(replays).isEqualTo(threads - 1);
        assertThat(count("payments")).isEqualTo(1);
        assertThat(count("idempotency_keys")).isEqualTo(1);
        UUID paymentId = UUID.fromString(jdbc.queryForObject("select id::text from payments", String.class));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> verify(processor, times(1)).charge(argThat(r -> r.paymentId().equals(paymentId))));
        Thread.sleep(200);
        verify(processor, times(1)).charge(argThat(r -> r.paymentId().equals(paymentId)));
    }
}
