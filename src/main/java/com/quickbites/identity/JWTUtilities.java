package com.quickbites.identity;


import java.time.Instant;
import java.time.temporal.ChronoUnit;
import javax.crypto.SecretKey;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class JWTUtilities {
    private final JwtEncoder encoder;

    public JWTUtilities(SecretKey key) {
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    public Jwt generateAccessToken(User user, java.util.UUID sessionId) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("quickbites-production").claim("sid", sessionId.toString())
                .subject(user.getUserName()).claim("uid", String.valueOf(user.getId()))
                .issuedAt(now).expiresAt(now.plus(15, ChronoUnit.MINUTES)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims));
    }
}
