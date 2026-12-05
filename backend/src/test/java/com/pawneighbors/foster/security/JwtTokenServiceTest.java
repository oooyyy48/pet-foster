package com.pawneighbors.foster.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pawneighbors.foster.security.jwt.JwtProperties;
import com.pawneighbors.foster.security.jwt.JwtTokenService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {
    @Test
    void verifiesSignatureAndRejectsTokensAtExpiry() throws Exception {
        var instant = Instant.parse("2030-01-01T00:00:00Z");
        var clock = Clock.fixed(instant, ZoneOffset.UTC);
        var ttl = Duration.ofMinutes(30);
        var props = new JwtProperties("phase-one-test-only-key-0000000000", ttl);
        var service = new JwtTokenService(props, clock);
        var token = service.issue(42);
        assertThat(service.verify(token)).hasValue(42L);
        assertThat(service.verify("not-a-token")).isEmpty();
        var otherSigner = new JwtTokenService(new JwtProperties("another-test-key-00000000000000000", ttl), clock);
        assertThat(otherSigner.verify(token)).isEmpty();
        var atExpiry = new JwtTokenService(props, Clock.fixed(instant.plus(ttl), ZoneOffset.UTC));
        assertThat(atExpiry.verify(token)).isEmpty();
        assertThatThrownBy(() -> new JwtTokenService(new JwtProperties("short", ttl), clock))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
