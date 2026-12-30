package com.quickbites.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
class RecoveryController {
    private final AccountVerification service;
    private final RequestLimits limits;
    RecoveryController(AccountVerification service, RequestLimits limits) { this.service = service; this.limits = limits; }
    record Request(@NotBlank @Email @Size(max=254) String email) {}
    record Reset(@NotBlank @Size(max=128) String token,@NotBlank @Size(min=12,max=72) String password) {}
    record Verification(@NotBlank @Size(max=128) String token) {}

    @PostMapping("/password-reset-requests") @ResponseStatus(HttpStatus.ACCEPTED)
    public void request(@Valid @RequestBody Request request) {
        limits.checkRecovery(request.email());
        service.request(request.email());
    }

    @PostMapping("/password-resets") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody Reset request) { service.confirm(request.token(),request.password()); }

    @PostMapping("/email-verifications") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody Verification request) { service.confirm(request.token(),null); }
}
