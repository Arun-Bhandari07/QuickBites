package com.quickbites.delivery;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class DeliveryController {
    private final DeliveryService service;
    DeliveryController(DeliveryService service) { this.service=service; }
    record Availability(@NotNull Boolean available) {}
    record Position(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                    @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
    record Confirmation(@NotNull UUID code, boolean cashReceived) {}

    @PutMapping("/delivery-agents/me/availability") @PreAuthorize("hasRole('DELIVERY_AGENT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void availability(Principal user, @Valid @RequestBody Availability body) {
        service.availability(user.getName(),body.available());
    }

    @GetMapping("/deliveries") @PreAuthorize("hasRole('DELIVERY_AGENT')")
    public Object assignments(Principal user, @RequestParam(defaultValue="0") long after) {
        return service.assignments(user.getName(),after);
    }

    @GetMapping("/orders/{id}/delivery") @PreAuthorize("hasAuthority('ORDER_READ_OWN')")
    public Object track(@PathVariable long id, Principal user) {
        return service.track(id,user.getName());
    }

    @PutMapping("/deliveries/{id}/location") @PreAuthorize("hasRole('DELIVERY_AGENT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void location(@PathVariable long id, Principal user, @Valid @RequestBody Position p) {
        service.location(id,user.getName(),p.latitude(),p.longitude());
    }

    @PostMapping("/deliveries/{id}/pickups") @PreAuthorize("hasRole('DELIVERY_AGENT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pickup(@PathVariable long id, Principal user) {
        service.pickup(id,user.getName());
    }

    @PostMapping("/deliveries/{id}/confirmations") @PreAuthorize("hasRole('DELIVERY_AGENT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@PathVariable long id, Principal user, @Valid @RequestBody Confirmation body) {
        service.confirm(id,user.getName(),body.code(),body.cashReceived());
    }

    @PostMapping("/deliveries/{id}/reassignments") @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void reassign(@PathVariable long id) {
        service.requeue(id);
    }
}
