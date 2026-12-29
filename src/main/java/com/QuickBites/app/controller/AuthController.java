package com.QuickBites.app.controller;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.services.AuthService;
import com.QuickBites.app.services.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@SecurityRequirements
public class AuthController {
    private final AuthService auth;
    private final UserService users;

    public AuthController(AuthService auth, UserService users) {
        this.auth = auth;
        this.users = users;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.authenticateUser(request);
    }

    @PostMapping("/signup/customer")
    @ResponseStatus(HttpStatus.CREATED)
    public UserProfileDTO register(@Valid @RequestBody CustomerRegisterRequest request) {
        return users.registerCustomer(request);
    }
}
