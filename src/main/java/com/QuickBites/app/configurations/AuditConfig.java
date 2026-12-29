package com.QuickBites.app.configurations;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@Configuration
@EnableJpaAuditing
public class AuditConfig {
    @Bean
    AuditorAware<String> auditor() {
        return () -> {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null) return Optional.of("system");
            if (auth instanceof AnonymousAuthenticationToken) return Optional.of("anonymous");
            return Optional.of("user:" + auth.getName());
        };
    }
}
