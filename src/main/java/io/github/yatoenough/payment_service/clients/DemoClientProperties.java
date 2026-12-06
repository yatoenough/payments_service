package io.github.yatoenough.payment_service.clients;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("payments.demo-client")
public record DemoClientProperties(@DefaultValue("demo") String name, String apiKey) {}
