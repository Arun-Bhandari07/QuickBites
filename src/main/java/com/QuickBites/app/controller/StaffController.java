package com.QuickBites.app.controller;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.services.StaffService;
import com.QuickBites.app.utilities.Pages;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/staff/orders")
public class StaffController {
    private final StaffService staff;
    public StaffController(StaffService staff) { this.staff = staff; }

    @GetMapping @PreAuthorize("hasAuthority('ORDER_READ_ALL')")
    public PagedModel<OrderResponseDTO> orders(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(staff.list(Pages.byId(page, size)));
    }

    @PatchMapping("/{id}/status") @PreAuthorize("hasAuthority('ORDER_UPDATE_STATUS')")
    public OrderResponseDTO update(@PathVariable Long id, @Valid @RequestBody StatusUpdateDTO body) {
        return staff.updateKitchenStatus(id, body.status());
    }
}
