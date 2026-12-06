package io.github.yatoenough.payment_service.idempotency;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("payments.idempotency")
public record IdempotencyProperties(@DefaultValue("24h") Duration ttl) {}
