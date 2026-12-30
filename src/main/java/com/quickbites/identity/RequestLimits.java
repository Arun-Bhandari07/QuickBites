package com.quickbites.identity;

import com.quickbites.shared.TooManyRequests;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
class RequestLimits {
    @Validated @ConfigurationProperties("quickbites.limits")
    record Policy(boolean enabled, @Positive int login, @Positive int signup, @Positive int read,
                  @Positive int write, @Positive int checkout) {}
    private final DefaultRedisScript<Long> bucket = new DefaultRedisScript<>();
    private final StringRedisTemplate redis;
    private final Policy policy;
    private final MeterRegistry metrics;

    RequestLimits(StringRedisTemplate redis, Policy policy, MeterRegistry metrics) {
        this.redis = redis;
        this.policy = policy;
        this.metrics = metrics;
        bucket.setLocation(new ClassPathResource("lua/limit.lua"));
        bucket.setResultType(Long.class);
    }

    Filter edge(HandlerExceptionResolver errors) { return filter(false, errors); }
    Filter account(HandlerExceptionResolver errors) { return filter(true, errors); }

    void checkLogin(String username) { checkIdentity("account", username, policy.login(), 60000); }
    void checkRecovery(String email) { checkIdentity("recovery",email.toLowerCase(java.util.Locale.ROOT),3,900000); }

    private void checkIdentity(String group, String username, int capacity, int period) {
        if (!policy.enabled()) return;
        try {
            Long wait = redis.execute(bucket, List.of("qb:v3:" + group + ":" + Credentials.digest(username)),
                    Integer.toString(capacity), Integer.toString(period));
            if (wait != null && wait > 0) {
                metrics.counter("quickbites.ratelimit.rejected", "policy", group).increment();
                throw new TooManyRequests(wait);
            }
        } catch (DataAccessException ex) {
            throw new org.springframework.dao.DataAccessResourceFailureException("Account limiter unavailable");
        }
    }

    private Filter filter(boolean userScope, HandlerExceptionResolver errors) {
        return (request, response, chain) -> {
            var req = (HttpServletRequest) request;
            var res = (HttpServletResponse) response;
            String path = req.getServletPath();
            if (path.isEmpty()) path = req.getRequestURI();
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (!policy.enabled() || !path.startsWith("/api/v1/") || path.equals("/api/v1/webhooks/stripe")
                    || (req.getMethod().equals("DELETE") && path.startsWith("/api/v1/auth/sessions"))
                    || (userScope && auth == null)) {
                chain.doFilter(req, res);
                return;
            }
            String group = req.getMethod().equals("GET") ? "read" : "write";
            if (path.startsWith("/api/v1/auth/") && req.getMethod().equals("POST")) {
                group = path.endsWith("registrations") ? "signup" : "login";
            } else if (path.equals("/api/v1/orders") && group.equals("write")) group = "checkout";
            int limit = switch (group) {
                case "login" -> policy.login();
                case "signup" -> policy.signup();
                case "checkout" -> policy.checkout();
                case "read" -> policy.read();
                default -> policy.write();
            };
            String scope = userScope ? "user:" + auth.getName() : "ip:" + req.getRemoteAddr();
            try {
                var wait = redis.execute(bucket, List.of("qb:v3:" + group + ":" + Credentials.digest(scope)),
                        Integer.toString(limit), group.equals("signup") ? "3600000" : "60000");
                if (wait != null && wait > 0) {
                    metrics.counter("quickbites.ratelimit.rejected", "policy", group).increment();
                    errors.resolveException(req, res, null, new TooManyRequests(wait));
                    return;
                }
            } catch (DataAccessException failure) {
                metrics.counter("quickbites.ratelimit.unavailable").increment();
                if (!group.equals("read")) {
                    errors.resolveException(req, res, null, new org.springframework.dao.DataAccessResourceFailureException("Rate limiter unavailable"));
                    return;
                }
            }
            chain.doFilter(req, res);
        };
    }
}
