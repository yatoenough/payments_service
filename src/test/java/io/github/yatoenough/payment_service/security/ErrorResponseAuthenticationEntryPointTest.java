package io.github.yatoenough.payment_service.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorResponseAuthenticationEntryPointTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final ErrorResponseAuthenticationEntryPoint entryPoint = new ErrorResponseAuthenticationEntryPoint(json);

    @Test
    void writesUnauthorizedErrorResponse() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/payments");
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(request, response, new InsufficientAuthenticationException("no auth"));

        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
        assertThat(body.get("error").asString()).isEqualTo("UNAUTHORIZED");
        assertThat(body.get("message").asString()).isEqualTo("Missing API key");
        assertThat(body.get("path").asString()).isEqualTo("/payments");
    }

    @Test
    void invalidKeyHasSpecificMessage() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(new MockHttpServletRequest("GET", "/payments"), response, new BadCredentialsException("bad"));

        assertThat(json.readTree(response.getContentAsString()).get("message").asString()).isEqualTo("Invalid API key");
    }
}
