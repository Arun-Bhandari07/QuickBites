package com.quickbites.routing;

import com.fasterxml.jackson.databind.JsonNode;
import com.quickbites.shared.Conflict;
import com.quickbites.shared.ResourceNotFoundException;
import java.net.http.HttpClient;
import java.security.Principal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

@RestController
class Routes {
    private final RestClient ors;
    private final JdbcTemplate db;
    private final String key;
    private final List<Double> origin;
    private final CircuitBreaker breaker = CircuitBreaker.of("routes", CircuitBreakerConfig.custom()
            .minimumNumberOfCalls(5).slidingWindowSize(10).failureRateThreshold(50)
            .waitDurationInOpenState(Duration.ofSeconds(30)).build());

    Routes(RestClient.Builder builder, JdbcTemplate db, @Value("${QB_ORS_KEY:}") String key,
           @Value("${QB_RESTAURANT_LAT:27.6883}") double lat, @Value("${QB_RESTAURANT_LON:83.4642}") double lon) {
        this.db = db;
        this.key = key;
        this.origin = List.of(lon,lat);
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(4));
        this.ors = builder.baseUrl("https://api.openrouteservice.org").requestFactory(factory).build();
    }

    @GetMapping("/api/v1/deliveries/{id}/route") @PreAuthorize("hasRole('DELIVERY_AGENT')")
    public JsonNode route(@PathVariable long id, Principal user) {
        var dest = db.queryForList("""
            select o.longitude,o.latitude from orders o join delivery d on d.order_id=o.id
            join _user u on u.id=d.agent_id where o.id=? and d.completed_at is null and u.user_name=?
            """,id,user.getName()).stream().findFirst().orElseThrow(() -> new ResourceNotFoundException("Delivery not found."));
        if (dest.containsValue(null) || key.isBlank()) throw new Conflict("ROUTE_UNAVAILABLE","Use the delivery address instead.");
        try {
            return breaker.executeSupplier(() -> ors.post().uri("/v2/directions/driving-car/geojson").header("Authorization",key)
                    .body(Map.of("coordinates",List.of(origin,List.of(dest.get("longitude"),dest.get("latitude")))))
                    .retrieve().body(JsonNode.class));
        } catch (RestClientException | CallNotPermittedException unavailable) {
            throw new com.quickbites.shared.ProviderUnavailable();
        }
    }
}
