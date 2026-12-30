package com.quickbites.identity;
import com.quickbites.shared.Pages;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Set;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class UserController {
    private final UserService users;
    public UserController(UserService users) { this.users = users; }
    public record Roles(@NotEmpty Set<@NotNull @Positive Integer> roleIds) {}
    public record Status(@NotNull Boolean suspended) {}

    @PutMapping("/admin/users/{id}/status") @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void status(@PathVariable int id, @Valid @RequestBody Status request) {
        users.setSuspended(id,request.suspended());
    }

    @GetMapping("/users/me")
    public UserProfileDTO profile(@AuthenticationPrincipal CustomUserDetails principal) {
        return users.get(principal.getUser().getId());
    }

    @PutMapping("/users/me")
    public UserProfileDTO edit(@AuthenticationPrincipal CustomUserDetails principal, @Valid @RequestBody UpdateProfileDTO body) {
        return users.update(principal.getUser().getId(), body);
    }

    @GetMapping("/admin/users") @PreAuthorize("hasAuthority('USER_READ')")
    public PagedModel<UserProfileDTO> list(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(users.list(Pages.byId(page, size)));
    }

    @GetMapping("/admin/users/{id}") @PreAuthorize("hasAuthority('USER_READ')")
    public UserProfileDTO get(@PathVariable int id) { return users.get(id); }

    @PostMapping("/admin/users") @PreAuthorize("hasAuthority('USER_CREATE')") @ResponseStatus(HttpStatus.CREATED)
    public UserProfileDTO add(@Valid @RequestBody CustomerRegisterRequest body) { return users.registerCustomer(body); }

    @PutMapping("/admin/users/{id}") @PreAuthorize("hasAuthority('USER_UPDATE')")
    public UserProfileDTO update(@PathVariable int id, @Valid @RequestBody UpdateProfileDTO body) {
        return users.update(id, body);
    }

    @PutMapping("/admin/users/{id}/roles") @PreAuthorize("hasRole('ADMIN')")
    public UserProfileDTO assign(@PathVariable int id, @Valid @RequestBody Roles body) {
        return users.assign(id, body.roleIds());
    }

    @DeleteMapping("/admin/users/{id}") @PreAuthorize("hasAuthority('USER_DELETE')") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable int id) { users.delete(id); }
}
