package io.github.yatoenough.payment_service.security;

import java.util.UUID;

/** Principal of a request authenticated with an API key. */
public record AuthenticatedClient(UUID id, String name) {}
