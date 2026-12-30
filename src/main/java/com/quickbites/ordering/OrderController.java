package com.quickbites.ordering;
import com.quickbites.shared.Pages;

import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService orders;
    private final Checkout checkout;
    public OrderController(OrderService orders, Checkout checkout) { this.orders = orders; this.checkout = checkout; }

    @GetMapping @PreAuthorize("hasAuthority('ORDER_READ_OWN')")
    public PagedModel<OrderResponseDTO> list(Authentication auth, @RequestParam(defaultValue="0") int page,
                                             @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(orders.getOrdersForUser(auth.getName(), Pages.byId(page, size)));
    }

    @GetMapping("/{id}") @PreAuthorize("hasAuthority('ORDER_READ_OWN')")
    public OrderResponseDTO get(@PathVariable Long id, Authentication auth) {
        return orders.getOrderByIdForUser(id, auth.getName());
    }

    @PostMapping @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public ResponseEntity<OrderResponseDTO> placeOrder(@Valid @RequestBody PlaceOrderRequestDTO body, Authentication auth,
                                                        @RequestHeader("Idempotency-Key") UUID key,
                                                        @RequestHeader(value="If-Match",required=false) String ifMatch) {
        var result = checkout.place(body, key, auth.getName(), ifMatch);
        return ResponseEntity.status(result.replay() ? 200 : 201).header("Location", "/api/v1/orders/" + result.order().orderId())
                .body(result.order());
    }

    @GetMapping("/{id}/status-history") @PreAuthorize("hasAuthority('ORDER_READ_OWN')")
    public Object history(@PathVariable long id, Authentication auth) { return orders.history(id, auth.getName()); }

    @PostMapping("/quotes") @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public ResponseEntity<com.quickbites.pricing.Pricing.Quote> quote(Authentication auth) {
        var result = checkout.quote(auth.getName());
        return ResponseEntity.ok().eTag(result.etag()).body(result);
    }

    @PostMapping("/{id}/cancellations") @PreAuthorize("hasAuthority('ORDER_CANCEL_OWN')")
    public OrderResponseDTO cancelOrder(@PathVariable Long id, Authentication auth) {
        return orders.cancelOrder(id, auth.getName());
    }
}
