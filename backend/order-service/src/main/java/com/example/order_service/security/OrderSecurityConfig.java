package com.example.order_service.security;

import com.example.common.security.JwtSigningKey;
import com.example.order_service.exception.ApiErrorResponse;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.ArrayList;
import java.util.Collection;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.MediaType;

@Configuration
public class OrderSecurityConfig {
    @Bean
    SecurityFilterChain orderSecurityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder,
            JwtAuthenticationConverter converter, ObjectMapper objectMapper) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                // bearer tokens only: never create (or accept) a server-side session
                .sessionManagement(session -> session.sessionCreationPolicy(
                        org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info", "/v3/api-docs/**",
                                "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // Stripe calls this without a token; every request is checked against its signature
                        .requestMatchers("/api/payments/webhooks/stripe").permitAll()
                        .requestMatchers("/api/payments/internal/**").hasAuthority("ROLE_ADMIN")
                        .requestMatchers("/api/internal/**").hasAuthority("ROLE_ADMIN")
                        .requestMatchers("/api/admin/orders/**").hasAuthority("ROLE_ADMIN")
                        .requestMatchers("/api/sales/**").hasAuthority("ROLE_ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> writeError(
                                request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                                "Authentication is required", objectMapper))
                        .accessDeniedHandler((request, response, exception) -> writeError(
                                request, response, HttpStatus.FORBIDDEN, "FORBIDDEN",
                                "You are not allowed to perform this action", objectMapper)))
                .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt
                        .decoder(jwtDecoder).jwtAuthenticationConverter(converter)))
                .build();
    }

    @Bean
    JwtDecoder orderJwtDecoder(@Value("${app.jwt.secret}") String encodedSecret) {
        SecretKey key = JwtSigningKey.from(encodedSecret);
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS384).build();
        OAuth2TokenValidator<Jwt> accessValidator = jwt -> "access".equals(jwt.getClaimAsString("tokenType"))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Access token required", null));
        decoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(), accessValidator));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter orderJwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Collection<GrantedAuthority> authorities = new ArrayList<>();
            String role = jwt.getClaimAsString("role");
            if (role != null) authorities.add(new SimpleGrantedAuthority(role));
            return authorities;
        });
        return converter;
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response,
            HttpStatus status, String code, String message, ObjectMapper objectMapper) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiErrorResponse error = ApiErrorResponse.create(status.value(), code, message, request.getRequestURI(),
                List.of());
        response.setHeader("X-Trace-Id", error.traceId());
        objectMapper.writeValue(response.getOutputStream(), error);
    }
}
