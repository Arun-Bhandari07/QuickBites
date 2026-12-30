package com.quickbites.identity;


import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final Sessions sessions;
    private final RequestLimits limits;
    private final AuthService auth;
    private final UserService users;

    public AuthController(AuthService auth, UserService users, Sessions sessions, RequestLimits limits) {
        this.limits = limits;
        this.sessions = sessions;
        this.auth = auth;
        this.users = users;
    }

    @SecurityRequirements
    @PostMapping("/sessions")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        limits.checkLogin(request.getUsername());
        return auth.authenticateUser(request);
    }

    public record Refresh(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=128) String refreshToken) {}

    @SecurityRequirements
    @PostMapping("/sessions/refresh")
    public LoginResponse refresh(@Valid @RequestBody Refresh body) { return auth.refresh(body.refreshToken()); }

    @DeleteMapping("/sessions/current") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(org.springframework.security.core.Authentication auth) {
        sessions.revoke((java.util.UUID) auth.getDetails());
    }

    @DeleteMapping("/sessions") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@org.springframework.security.core.annotation.AuthenticationPrincipal CustomUserDetails principal) {
        sessions.revokeAll(principal.getUser().getId());
    }

    @SecurityRequirements
    @PostMapping("/registrations")
    @ResponseStatus(HttpStatus.CREATED)
    public UserProfileDTO register(@Valid @RequestBody CustomerRegisterRequest request) {
        return users.registerCustomer(request);
    }
}
