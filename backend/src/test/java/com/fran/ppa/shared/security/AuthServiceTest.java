package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fran.ppa.shared.error.TooManyRequestsException;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** El servicio de login sin Spring: tiempo fijo para iat y exp, y el orden de «reponer intentos». */
class AuthServiceTest {

    private static final Instant AHORA = Instant.parse("2030-01-01T10:00:00Z");
    private static final String CLAVE = "x".repeat(32);

    private final Clock reloj = Clock.fixed(AHORA, ZoneOffset.UTC);
    private final AuthenticationManager autenticador = mock(AuthenticationManager.class);
    private final LoginRateLimiter limitador =
            new LoginRateLimiter(reloj, Duration.ofMinutes(1), 5, 10, Duration.ofHours(24), 100);
    private final AuthService servicio = new AuthService(
            autenticador,
            new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(CLAVE.getBytes(), "HmacSHA256"))),
            Duration.ofHours(1), "ppa-test", limitador, reloj);

    private void usuarioConRoles(String nombreCanonico, GrantedAuthority... roles) {
        when(autenticador.authenticate(any())).thenAnswer(inv -> {
            var intento = (UsernamePasswordAuthenticationToken) inv.getArgument(0);
            if ("mal".equals(intento.getCredentials())) throw new BadCredentialsException("credenciales");
            return UsernamePasswordAuthenticationToken.authenticated(nombreCanonico, null, List.of(roles));
        });
    }

    @Test
    void iatYExpSalenDelRelojInyectado() {
        usuarioConRoles("admin", new SimpleGrantedAuthority("ROLE_ADMIN"));
        var token = servicio.login("ADMIN", "admin", "1.1.1.1").token();

        var jwt = decodificarSinCaducidad(token);
        assertThat(jwt.getIssuedAt()).isEqualTo(AHORA);
        assertThat(jwt.getExpiresAt()).isEqualTo(AHORA.plus(Duration.ofHours(1)));
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ppa-test");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(jwt.getSubject()).as("canónico, no lo escrito").isEqualTo("admin");
        assertThat(jwt.getId()).isNotBlank();
    }

    private org.springframework.security.oauth2.jwt.Jwt decodificarSinCaducidad(String token) {
        var decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(CLAVE.getBytes(), "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(jwt -> org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success());
        return decoder.decode(token);
    }

    @Test
    void unLoginCorrectoReiniciaLosIntentosFallidos() {
        usuarioConRoles("admin", new SimpleGrantedAuthority("ROLE_ADMIN"));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> servicio.login("admin", "mal", "1.1.1.1")).isInstanceOf(BadCredentialsException.class);
        }
        servicio.login("admin", "admin", "1.1.1.1");

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> servicio.login("admin", "mal", "1.1.1.1")).isInstanceOf(BadCredentialsException.class);
        }
        assertThatCode(() -> servicio.login("admin", "admin", "1.1.1.1")).doesNotThrowAnyException();
    }

    @Test
    void unUsuarioSinExactamenteUnRolFallaYNoReiniciaLosIntentos() {
        usuarioConRoles("raro", new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_VIEWER"));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> servicio.login("raro", "mal", "1.1.1.1")).isInstanceOf(BadCredentialsException.class);
        }

        // Contraseña correcta pero rol mal configurado: es el quinto intento y no repone nada.
        assertThatThrownBy(() -> servicio.login("raro", "ok", "1.1.1.1")).isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> servicio.login("raro", "ok", "1.1.1.1")).isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void sinRolesDeAplicacionTampocoReiniciaLosIntentos() {
        usuarioConRoles("sin-rol", new SimpleGrantedAuthority("OTRA"));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> servicio.login("sin-rol", "mal", "1.1.1.1")).isInstanceOf(BadCredentialsException.class);
        }
        assertThatThrownBy(() -> servicio.login("sin-rol", "ok", "1.1.1.1")).isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> servicio.login("sin-rol", "ok", "1.1.1.1")).isInstanceOf(TooManyRequestsException.class);
    }
}
