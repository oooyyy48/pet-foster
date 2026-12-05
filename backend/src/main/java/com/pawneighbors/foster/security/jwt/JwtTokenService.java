package com.pawneighbors.foster.security.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.util.Date;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {
    private static final String ISSUER = "pawneighbors-foster";
    private final MACSigner signer;
    private final MACVerifier verifier;
    private final Duration ttl;
    private final Clock clock;

    public JwtTokenService(JwtProperties properties, Clock clock) throws JOSEException {
        var key = properties.secret().getBytes(StandardCharsets.UTF_8);
        if (key.length < 32 || properties.secret().isBlank()) {
            throw new IllegalArgumentException("JWT_SECRET must contain at least 32 bytes");
        }
        ttl = properties.ttl();
        if (ttl.compareTo(Duration.ofSeconds(1)) < 0 || ttl.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException("JWT_TTL must be between one second and one hour");
        }
        this.signer = new MACSigner(key);
        this.verifier = new MACVerifier(key);
        this.clock = clock;
    }

    public String issue(long accountId) {
        return issue(accountId, 0);
    }

    public String issue(long accountId, long version) {
        var now = clock.instant();
        var claims = new JWTClaimsSet.Builder().issuer(ISSUER).subject(Long.toString(accountId))
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plus(ttl)))
                .claim("cv", version).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(signer);
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("JWT signing failed", exception);
        }
    }

    public long expiresInSeconds() {
        return ttl.toSeconds();
    }

    public OptionalLong verify(String token) {
        var session = verifySession(token);
        return session.isPresent() ? OptionalLong.of(session.get().accountId()) : OptionalLong.empty();
    }

    public Optional<Session> verifySession(String token) {
        try {
            var jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            var claims = jwt.getJWTClaimsSet();
            var now = clock.instant();
            if (!ISSUER.equals(claims.getIssuer()) || claims.getExpirationTime() == null
                    || !claims.getExpirationTime().toInstant().isAfter(now)
                    || claims.getIssueTime() == null || claims.getIssueTime().toInstant().isAfter(now)) {
                return Optional.empty();
            }
            long accountId = Long.parseLong(claims.getSubject());
            Long version = claims.getLongClaim("cv");
            return accountId > 0 ? Optional.of(new Session(accountId, version == null ? 0 : version)) : Optional.empty();
        } catch (ParseException | JOSEException | NumberFormatException exception) {
            return Optional.empty();
        }
    }

    public record Session(long accountId, long version) {}
}
