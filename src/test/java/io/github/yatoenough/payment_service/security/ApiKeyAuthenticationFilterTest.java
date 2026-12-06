package io.github.yatoenough.payment_service.security;

import io.github.yatoenough.payment_service.clients.ClientsService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApiKeyAuthenticationFilterTest {

    @Mock
    ClientsService clients;

    @Mock
    AuthenticationEntryPoint entryPoint;

    @Mock
    FilterChain chain;

    ApiKeyAuthenticationFilter filter;
    MockHttpServletRequest request;
    MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        filter = new ApiKeyAuthenticationFilter(clients, entryPoint);
        request = new MockHttpServletRequest("GET", "/payments");
        response = new MockHttpServletResponse();
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validKeyAuthenticatesClient() throws Exception {
        AuthenticatedClient client = new AuthenticatedClient(UUID.randomUUID(), "acme");
        when(clients.authenticate("sk_good")).thenReturn(Optional.of(client));
        request.addHeader("Authorization", "Bearer sk_good");

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(client);
        assertThat(SecurityContextHolder.getContext().getAuthentication().isAuthenticated()).isTrue();
        verify(chain).doFilter(request, response);
    }

    @Test
    void schemeIsCaseInsensitive() throws Exception {
        when(clients.authenticate("sk_good")).thenReturn(Optional.of(new AuthenticatedClient(UUID.randomUUID(), "acme")));
        request.addHeader("Authorization", "bearer sk_good");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void invalidKeyIsRejectedWithoutContinuingChain() throws Exception {
        when(clients.authenticate("sk_bad")).thenReturn(Optional.empty());
        request.addHeader("Authorization", "Bearer sk_bad");

        filter.doFilter(request, response, chain);

        verify(entryPoint).commence(eq(request), eq(response), any(AuthenticationException.class));
        verify(chain, never()).doFilter(any(), any());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void missingHeaderContinuesUnauthenticated() throws Exception {
        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(clients, entryPoint);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void nonBearerHeaderIsIgnored() throws Exception {
        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(clients);
    }
}
