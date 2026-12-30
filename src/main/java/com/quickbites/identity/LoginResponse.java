package com.quickbites.identity;


import java.time.Instant;
import java.util.Set;

public record LoginResponse(int id, String username, String accessToken, Instant accessTokenExpiry,
                            Set<String> roles, Set<String> permissions, String refreshToken) {}
