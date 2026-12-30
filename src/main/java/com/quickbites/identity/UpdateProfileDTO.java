package com.quickbites.identity;


import jakarta.validation.constraints.*;

public record UpdateProfileDTO(@NotBlank @Size(max=80) String firstName,
                               @NotBlank @Size(max=80) String lastName,
                               @Email @NotBlank @Size(max=254) String email,
                               @Pattern(regexp="\\+?[0-9]{7,20}") String phone) {}
