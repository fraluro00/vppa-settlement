package com.fran.ppa.shared.security;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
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
    private final Clock clock;

    public AuthService(AuthenticationManager authManager, JwtEncoder jwtEncoder,
                       @Value("${app.security.jwt-expiration}") Duration jwtExpiration,
                       @Value("${app.security.jwt-issuer}") String jwtIssuer,
                       LoginRateLimiter rateLimiter, Clock clock) {
        this.authManager = authManager;
        this.jwtEncoder = jwtEncoder;
        this.jwtExpiration = jwtExpiration;
        this.jwtIssuer = jwtIssuer;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /** {@code username} es el nombre canónico del usuario, no lo que se escribió en el formulario («ADMIN» → «admin»). */
    public record LoginResponse(String token, String role, String username, long expiresIn) {}

    /** Lanza TooManyRequestsException, sin ni siquiera comprobar la contraseña, si la IP o el usuario están bloqueados. */
    public LoginResponse login(String username, String rawPassword, String clientIp) {
        // El intento se cuenta ya, antes de comprobar la contraseña; si falla no hay nada más que hacer.
        rateLimiter.acquire(clientIp, username);
        var authentication = authManager.authenticate(
                new UsernamePasswordAuthenticationToken(username, rawPassword));

        var roleAuthorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .toList();
        if (roleAuthorities.size() != 1) {
            throw new IllegalStateException(
                    "El usuario debe tener exactamente un rol, encontrado: " + roleAuthorities.size());
        }
        String role = roleAuthorities.get(0).replace("ROLE_", "");

        var now = clock.instant();
        var claims = JwtClaimsSet.builder()
                .issuer(jwtIssuer)
                .id(UUID.randomUUID().toString()) // jti: identifica cada token (trazabilidad y futura revocación)
                .subject(authentication.getName()) // canónico: «ADMIN» y «admin» son la misma persona y los mismos datos
                .claim("role", role)
                .issuedAt(now)
                .expiresAt(now.plus(jwtExpiration))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // Solo ahora el login es un éxito: con un usuario mal configurado (varios roles) no se reponen los intentos.
        rateLimiter.recordSuccess(clientIp, username);
        return new LoginResponse(token, role, authentication.getName(), jwtExpiration.toSeconds());
    }
}
