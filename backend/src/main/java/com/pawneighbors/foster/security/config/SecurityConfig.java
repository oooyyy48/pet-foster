package com.pawneighbors.foster.security.config;

import com.pawneighbors.foster.account.service.AccountIdentityService;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.RequestIdFilter;
import com.pawneighbors.foster.security.jwt.JwtAuthenticationFilter;
import com.pawneighbors.foster.security.jwt.JwtTokenService;
import jakarta.servlet.DispatcherType;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtTokenService tokens,
                                           AccountIdentityService identities, SecurityErrorWriter errors,
                                           UrlBasedCorsConfigurationSource cors) {
        return http.csrf(AbstractHttpConfigurer::disable)
                .cors(config -> config.configurationSource(cors))
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(config -> config
                        .authenticationEntryPoint((req, res, ex) -> errors.write(res, ErrorCode.UNAUTHENTICATED))
                        .accessDeniedHandler((req, res, ex) -> errors.write(res, ErrorCode.FORBIDDEN)))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/ws").permitAll()
                        .requestMatchers("/api/v1/chat/**", "/api/v1/order-conversations/**").hasAnyRole("CUSTOMER","INSTITUTION")
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/recovery/complete").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/institutions", "/api/v1/institutions/{id}",
                                "/api/v1/institutions/{id}/media/{fileId}", "/api/v1/institutions/{id}/reviews", "/api/v1/services/{id}",
                                "/api/v1/services/{id}/availability", "/api/v1/services/{id}/media/{fileId}").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/institution/**").hasRole("INSTITUTION")
                        .requestMatchers("/api/v1/me/profile", "/api/v1/me/profile/avatar", "/api/v1/pets/**", "/api/v1/orders/**",
                                "/api/v1/favorites/**", "/api/v1/complaints/**", "/api/v1/wallet/**", "/api/v1/assistant/**")
                        .hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/**").authenticated()
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtAuthenticationFilter(tokens, identities, errors),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(@Value("${foster.cors.origins}") String origins) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip)
                .filter(origin -> !origin.isEmpty()).toList());
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", RequestIdFilter.HEADER));
        cors.setExposedHeaders(List.of(RequestIdFilter.HEADER));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", cors);
        return source;
    }
}
