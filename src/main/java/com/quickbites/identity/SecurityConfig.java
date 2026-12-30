package com.quickbites.identity;


import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    AuthenticationManager authenticationManager(CustomUserDetailsService users, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecretKey jwtKey(@Value("${quickbites.jwt-secret}") String encoded) {
        byte[] key = Base64.getDecoder().decode(encoded);
        if (key.length != 32) throw new IllegalStateException("QB_JWT_SECRET must encode 32 random bytes");
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("quickbites-production"));
        return decoder;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, CustomUserDetailsService users, Sessions sessions,
            RequestLimits limits,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        AuthenticationEntryPoint unauthorized = (req, res, ex) -> errors.resolveException(req, res, null, ex);
        AccessDeniedHandler forbidden = (req, res, ex) -> errors.resolveException(req, res, null, ex);
        return http
                .addFilterBefore(limits.edge(errors), org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter.class)
                .addFilterAfter(limits.account(errors), org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter.class)
                .csrf(csrf -> csrf.disable()) // Bearer header only; no session or auth cookies.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/sessions", "/api/v1/auth/registrations",
                                "/api/v1/auth/sessions/refresh", "/api/v1/auth/email-verifications",
                                "/api/v1/auth/password-reset-requests", "/api/v1/auth/password-resets",
                                "/api/v1/webhooks/stripe").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/catalog/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**",
                                "/actuator/health/**", "/actuator/prometheus").permitAll()
                        .requestMatchers("/api/v1/admin/roles/**", "/api/v1/admin/permissions/**",
                                "/api/v1/admin/users/*/roles").hasRole("ADMIN")
                        .requestMatchers("/api/v1/**").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                            // Resolve current grants on every request. A deleted account cannot reuse its JWT.
                            try {
                                var principal = users.loadUserByUsername(token.getSubject());
                                String sid = token.getClaimAsString("sid");
                                if (sid == null || token.getExpiresAt() == null || !principal.isEnabled()
                                        || !String.valueOf(principal.getUser().getId()).equals(token.getClaimAsString("uid"))
                                        || !sessions.active(sid, principal.getUser().getId())) {
                                    throw new BadCredentialsException("Invalid subject");
                                }
                                var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
                                auth.setDetails(java.util.UUID.fromString(sid));
                                return auth;
                            } catch (UsernameNotFoundException ex) {
                                throw new BadCredentialsException("Invalid subject");
                            } catch (DataAccessException ex) {
                                throw new AuthenticationServiceException("Account lookup failed", ex);
                            }
                        })))
                .build();
    }
}
