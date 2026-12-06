package io.github.yatoenough.payment_service.idempotency;

public record CachedResponse(int status, String body) {}
