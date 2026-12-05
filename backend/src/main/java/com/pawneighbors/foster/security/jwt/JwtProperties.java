package com.pawneighbors.foster.security.jwt;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("foster.jwt")
public record JwtProperties(String secret, Duration ttl) {
}
