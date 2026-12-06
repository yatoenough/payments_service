package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.dto.PaymentDto;
import io.github.yatoenough.payment_service.idempotency.exception.IdempotencyKeyReusedException;
import io.github.yatoenough.payment_service.payments.exception.PaymentNotFoundException;
import io.github.yatoenough.payment_service.clients.ClientsService;
import io.github.yatoenough.payment_service.security.AuthenticatedClient;
import io.github.yatoenough.payment_service.security.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.util.Optional;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PaymentsController.class)
@Import(SecurityConfig.class)
class PaymentsControllerTest {

    static final UUID CLIENT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    WebApplicationContext context;

    @MockitoBean
    ClientsService clients;

    MockMvc mvc;

    @BeforeEach
    void authenticate() {
        when(clients.authenticate("sk_test")).thenReturn(Optional.of(new AuthenticatedClient(CLIENT_ID, "test")));
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, "Bearer sk_test"))
                .build();
    }

    @MockitoBean
    PaymentsService service;

    private Payment payment(UUID id) {
        Payment p = new Payment();
        p.setId(id);
        p.setAmount(1000);
        p.setCurrency("USD");
        p.setStatus(PaymentStatus.PENDING);
        p.setCreatedAt(Instant.now());
        p.setUpdatedAt(Instant.now());
        return p;
    }

    @Test
    void getReturnsPayment() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.getPaymentById(CLIENT_ID, id)).thenReturn(payment(id));

        mvc.perform(get("/payments/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.amount").value(1000))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void getReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.getPaymentById(CLIENT_ID, id)).thenThrow(new PaymentNotFoundException(id));

        mvc.perform(get("/payments/{id}", id)).andExpect(status().isNotFound());
    }

    private CreatePaymentResult result(UUID id, boolean replayed) {
        return new CreatePaymentResult(201, PaymentDto.from(payment(id)), replayed);
    }

    @Test
    void postReturns201WithLocation() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.createPayment(eq(CLIENT_ID), eq("k1"), any(CreatePaymentDto.class))).thenReturn(result(id, false));

        mvc.perform(post("/payments")
                        .header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"currency\":\"USD\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/payments/" + id))
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.id").value(id.toString()));
    }

    @Test
    void replayIsMarkedWithHeader() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.createPayment(eq(CLIENT_ID), eq("k1"), any(CreatePaymentDto.class))).thenReturn(result(id, true));

        mvc.perform(post("/payments")
                        .header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"currency\":\"USD\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(header().string("Location", "http://localhost/payments/" + id));
    }

    @Test
    void missingIdempotencyKeyIsRejected() throws Exception {
        mvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"currency\":\"USD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MISSING_HEADER"));
    }

    @Test
    void blankIdempotencyKeyIsRejected() throws Exception {
        mvc.perform(post("/payments")
                        .header("Idempotency-Key", " ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"currency\":\"USD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }

    @Test
    void tooLongIdempotencyKeyIsRejected() throws Exception {
        mvc.perform(post("/payments")
                        .header("Idempotency-Key", "x".repeat(256))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"currency\":\"USD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }

    @Test
    void reusedKeyWithDifferentPayloadIs422() throws Exception {
        when(service.createPayment(eq(CLIENT_ID), eq("k1"), any(CreatePaymentDto.class)))
                .thenThrow(new IdempotencyKeyReusedException("k1"));

        mvc.perform(post("/payments")
                        .header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"currency\":\"USD\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void listReturnsPageWithDefaults() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.listPayments(eq(CLIENT_ID), isNull(), isNull(), eq(PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")))))
                .thenReturn(new PageImpl<>(List.of(payment(id)), PageRequest.of(0, 20), 1));

        mvc.perform(get("/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void listPassesFiltersAndPaging() throws Exception {
        when(service.listPayments(eq(CLIENT_ID), eq(PaymentStatus.SUCCEEDED), eq("USD"),
                eq(PageRequest.of(2, 5, Sort.by(Sort.Direction.DESC, "createdAt")))))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(2, 5), 0));

        mvc.perform(get("/payments").param("status", "SUCCEEDED").param("currency", "USD")
                        .param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void listRejectsOversizedPage() throws Exception {
        mvc.perform(get("/payments").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }

    @Test
    void listRejectsNegativePage() throws Exception {
        mvc.perform(get("/payments").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }

    @Test
    void listRejectsUnknownStatus() throws Exception {
        mvc.perform(get("/payments").param("status", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }

    @Test
    void listRejectsInvalidCurrency() throws Exception {
        mvc.perform(get("/payments").param("currency", "xx"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }
}
