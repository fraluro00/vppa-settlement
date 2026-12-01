package com.fran.ppa.shared.security;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final AuthenticationManager authManager;
    private final JwtEncoder jwtEncoder;
    private final Duration jwtExpiration;
    private final String jwtIssuer;
    private final LoginRateLimiter rateLimiter;

    public AuthService(AuthenticationManager authManager, JwtEncoder jwtEncoder,
                       @Value("${app.security.jwt-expiration}") Duration jwtExpiration,
                       @Value("${app.security.jwt-issuer}") String jwtIssuer,
                       LoginRateLimiter rateLimiter) {
        this.authManager = authManager;
        this.jwtEncoder = jwtEncoder;
        this.jwtExpiration = jwtExpiration;
        this.jwtIssuer = jwtIssuer;
        this.rateLimiter = rateLimiter;
    }

    public record LoginResponse(String token, String role, long expiresIn) {}

    /** Lanza TooManyRequestsException, sin ni siquiera comprobar la contraseña, si la IP o el usuario están bloqueados. */
    public LoginResponse login(String username, String rawPassword, String clientIp) {
        rateLimiter.checkAllowed(clientIp, username);
        Authentication authentication;
        try {
            authentication = authManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, rawPassword));
        } catch (AuthenticationException e) {
            rateLimiter.recordFailure(clientIp, username);
            throw e;
        }
        rateLimiter.recordSuccess(clientIp, username);

        var roleAuthorities = authentication.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .filter(a -> a.startsWith("ROLE_"))
                .toList();
        if (roleAuthorities.size() != 1) {
            throw new IllegalStateException(
                    "El usuario debe tener exactamente un rol, encontrado: " + roleAuthorities.size());
        }
        String role = roleAuthorities.get(0).replace("ROLE_", "");

        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(jwtIssuer)
                .id(UUID.randomUUID().toString()) // jti: identifica cada token (trazabilidad y futura revocación)
                .subject(username)
                .claim("role", role)
                .issuedAt(now)
                .expiresAt(now.plus(jwtExpiration))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        return new LoginResponse(token, role, jwtExpiration.toSeconds());
    }
}
