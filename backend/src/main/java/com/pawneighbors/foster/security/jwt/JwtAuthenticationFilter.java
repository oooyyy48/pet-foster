package com.pawneighbors.foster.security.jwt;

import com.pawneighbors.foster.account.service.AccountIdentityService;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.config.InstitutionStaffPolicy;
import com.pawneighbors.foster.security.config.SecurityErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenService tokens;
    private final AccountIdentityService identities;
    private final SecurityErrorWriter errors;

    public JwtAuthenticationFilter(JwtTokenService tokens, AccountIdentityService identities, SecurityErrorWriter errors) {
        this.tokens = tokens;
        this.identities = identities;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return "POST".equals(request.getMethod()) && (path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/register") || path.equals("/api/v1/auth/recovery/complete"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null) {
            chain.doFilter(request, response);
            return;
        }
        var subject = header.length() <= 2048 && header.regionMatches(true, 0, "Bearer ", 0, 7)
                ? tokens.verifySession(header.substring(7)) : java.util.Optional.<JwtTokenService.Session>empty();
        var actor = subject.map(session -> identities.findSessionActor(session.accountId(), session.version())).orElse(null);
        if (actor == null) {
            errors.write(response, ErrorCode.UNAUTHENTICATED);
            return;
        }
        if (actor.isStaff() && !InstitutionStaffPolicy.allows(request.getMethod(), request.getServletPath(),
                actor.mustChangePassword())) {
            errors.write(response, ErrorCode.FORBIDDEN);
            return;
        }
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(actor, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + actor.role().name()))));
        SecurityContextHolder.setContext(context);
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
