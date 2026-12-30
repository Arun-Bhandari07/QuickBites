package com.quickbites.inventory;

import com.quickbites.shared.BadRequestException;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/inventory/{variant}")
@PreAuthorize("hasRole('ADMIN')")
class InventoryController {
    private final Inventory inventory;
    InventoryController(Inventory inventory) { this.inventory = inventory; }
    record Adjustment(@Min(-100000) @Max(100000) int delta) {}
    record Stock(long variantId, int available) {}

    @GetMapping
    public Stock stock(@PathVariable long variant) { return new Stock(variant, inventory.available(variant)); }

    @PostMapping("/adjustments")
    public Stock adjust(@PathVariable long variant, @RequestHeader("Idempotency-Key") UUID key,
                        @Valid @RequestBody Adjustment body) {
        if (body.delta()==0) throw new BadRequestException("Specify a non-zero adjustment.");
        return new Stock(variant, inventory.adjust(variant, body.delta(), key));
    }
}
