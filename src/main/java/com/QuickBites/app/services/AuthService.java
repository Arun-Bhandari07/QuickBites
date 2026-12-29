package com.QuickBites.app.services;

import com.QuickBites.app.DTO.LoginRequest;
import com.QuickBites.app.DTO.LoginResponse;
import com.QuickBites.app.mapper.UserMapper;
import com.QuickBites.app.utilities.JWTUtilities;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.springframework.security.authentication.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final AuthenticationManager authManager;
    private final JWTUtilities jwtUtilities;

    public AuthService(AuthenticationManager authManager, JWTUtilities jwtUtilities) {
        this.authManager = authManager;
        this.jwtUtilities = jwtUtilities;
    }

    public LoginResponse authenticateUser(LoginRequest request) {
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadCredentialsException("Invalid credentials");
        }
        var auth = authManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                request.getUsername(), request.getPassword()));
        var user = ((CustomUserDetails) auth.getPrincipal()).getUser();
        var jwt = jwtUtilities.generateAccessToken(user);
        var grants = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(name -> !name.startsWith("ROLE_")).collect(Collectors.toSet());
        return new LoginResponse(user.getId(), user.getUserName(), jwt.getTokenValue(), jwt.getExpiresAt(),
                UserMapper.toDto(user).roles(), grants);
    }
}
