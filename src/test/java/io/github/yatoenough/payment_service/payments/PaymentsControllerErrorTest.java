package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.exception.PaymentNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PaymentsController.class)
class PaymentsControllerErrorTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    PaymentsService service;

    @Test
    void notFoundReturnsErrorResponse() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.getPaymentById(id)).thenThrow(new PaymentNotFoundException(id));

        mvc.perform(get("/payments/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Payment not found: " + id))
                .andExpect(jsonPath("$.path").value("/payments/" + id))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    void negativeAmountIsRejected() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":-5,\"currency\":\"USD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"))
                .andExpect(jsonPath("$.fieldErrors[0].message").exists());
    }

    @Test
    void zeroAmountIsRejected() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":0,\"currency\":\"USD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }

    @Test
    void missingAmountIsRejected() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currency\":\"USD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
    }

    @Test
    void invalidCurrencyIsRejected() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10,\"currency\":\"XYZ\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("currency"));
    }

    @Test
    void allViolationsAreReported() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(2));
    }

    @Test
    void malformedJsonIsRejected() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.path").value("/payments"));
    }

    @Test
    void malformedUuidIsBadRequest() throws Exception {
        mvc.perform(get("/payments/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }

    @Test
    void unknownRouteReturnsErrorResponse() throws Exception {
        mvc.perform(get("/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void wrongMethodReturnsErrorResponse() throws Exception {
        mvc.perform(put("/payments"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unsupportedMediaTypeReturnsErrorResponse() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key", "k1").contentType(MediaType.TEXT_PLAIN).content("hi"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void unexpectedExceptionHidesInternals() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.getPaymentById(id)).thenThrow(new IllegalStateException("db password leaked"));

        mvc.perform(get("/payments/{id}", id))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Unexpected error"));
    }
}
