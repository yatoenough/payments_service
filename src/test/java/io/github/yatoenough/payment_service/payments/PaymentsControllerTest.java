package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.exception.PaymentNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PaymentsController.class)
class PaymentsControllerTest {

    @Autowired
    MockMvc mvc;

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
        when(service.getPaymentById(id)).thenReturn(payment(id));

        mvc.perform(get("/payments/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.amount").value(1000))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void getReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.getPaymentById(id)).thenThrow(new PaymentNotFoundException(id));

        mvc.perform(get("/payments/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void postReturns201WithLocation() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.createNewPayment(any(CreatePaymentDto.class))).thenReturn(payment(id));

        mvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"currency\":\"USD\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/payments/" + id))
                .andExpect(jsonPath("$.id").value(id.toString()));
    }
}
