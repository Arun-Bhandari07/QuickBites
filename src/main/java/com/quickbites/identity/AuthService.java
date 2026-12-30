package com.quickbites.identity;


import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.springframework.security.authentication.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final AuthenticationManager authManager;
    private final JWTUtilities jwtUtilities;

    private final Sessions sessions;
    private final CustomUserDetailsService users;

    public AuthService(AuthenticationManager authManager, JWTUtilities jwtUtilities, Sessions sessions, CustomUserDetailsService users) {
        this.sessions = sessions;
        this.users = users;
        this.authManager = authManager;
        this.jwtUtilities = jwtUtilities;
    }

    @org.springframework.transaction.annotation.Transactional
    public LoginResponse authenticateUser(LoginRequest request) {
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadCredentialsException("Invalid credentials");
        }
        var auth = authManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                request.getUsername(), request.getPassword()));
        var principal = (CustomUserDetails) auth.getPrincipal();
        return issue(principal, sessions.start(principal.getUser()));
    }

    public LoginResponse refresh(String token) {
        var grant = sessions.rotate(token);
        return issue(users.loadUserByUsername(grant.username()), grant);
    }

    private LoginResponse issue(CustomUserDetails principal, Sessions.Grant grant) {
        var user = principal.getUser();
        var jwt = jwtUtilities.generateAccessToken(user, grant.id());
        var grants = principal.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(name -> !name.startsWith("ROLE_")).collect(Collectors.toSet());
        return new LoginResponse(user.getId(), user.getUserName(), jwt.getTokenValue(), jwt.getExpiresAt(),
                UserMapper.toDto(user).roles(), grants, grant.refreshToken());
    }
}
