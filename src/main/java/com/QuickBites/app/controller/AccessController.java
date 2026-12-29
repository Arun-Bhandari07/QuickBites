package com.QuickBites.app.controller;

import com.QuickBites.app.DTO.AccessDTO.*;
import com.QuickBites.app.services.AccessService;
import com.QuickBites.app.utilities.Pages;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AccessController {
    private final AccessService access;
    public AccessController(AccessService access) { this.access = access; }

    @GetMapping("/roles")
    public PagedModel<RoleResponse> roles(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(access.roles(Pages.byId(page, size)));
    }
    @GetMapping("/roles/{id}")
    public RoleResponse role(@PathVariable int id) { return access.getRole(id); }
    @PostMapping("/roles") @ResponseStatus(HttpStatus.CREATED)
    public RoleResponse createRole(@Valid @RequestBody RoleRequest body) { return access.saveRole(null, body); }
    @PutMapping("/roles/{id}")
    public RoleResponse updateRole(@PathVariable int id, @Valid @RequestBody RoleRequest body) { return access.saveRole(id, body); }
    @DeleteMapping("/roles/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRole(@PathVariable int id) { access.deleteRole(id); }

    @GetMapping("/permissions")
    public PagedModel<PermissionResponse> permissions(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(access.permissions(Pages.byId(page, size)));
    }
    @GetMapping("/permissions/{id}")
    public PermissionResponse permission(@PathVariable int id) { return access.getPermission(id); }
    @PostMapping("/permissions") @ResponseStatus(HttpStatus.CREATED)
    public PermissionResponse createPermission(@Valid @RequestBody PermissionRequest body) { return access.savePermission(null, body); }
    @PutMapping("/permissions/{id}")
    public PermissionResponse updatePermission(@PathVariable int id, @Valid @RequestBody PermissionRequest body) {
        return access.savePermission(id, body);
    }
    @DeleteMapping("/permissions/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePermission(@PathVariable int id) { access.deletePermission(id); }
}
