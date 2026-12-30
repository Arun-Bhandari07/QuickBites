package com.quickbites.identity;


import java.time.Instant;
import java.util.Set;

public record UserProfileDTO(int id, String userName, String firstName, String lastName,
                             String email, String phone, Set<String> roles, Instant createdAt, Instant updatedAt) {}
