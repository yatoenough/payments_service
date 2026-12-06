package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.clients.ClientsService;
import io.github.yatoenough.payment_service.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentsController.class)
@Import(SecurityConfig.class)
class PaymentsControllerSecurityTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    PaymentsService service;

    @MockitoBean
    ClientsService clients;

    @Test
    void missingKeyIsUnauthorized() throws Exception {
        mvc.perform(get("/payments"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Missing API key"))
                .andExpect(jsonPath("$.path").value("/payments"));
    }

    @Test
    void invalidKeyIsUnauthorized() throws Exception {
        when(clients.authenticate("sk_wrong")).thenReturn(Optional.empty());

        mvc.perform(post("/payments").header(HttpHeaders.AUTHORIZATION, "Bearer sk_wrong"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid API key"));
    }

    @Test
    void unknownRouteWithoutKeyIsUnauthorizedNotNotFound() throws Exception {
        mvc.perform(get("/nope"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }
}
