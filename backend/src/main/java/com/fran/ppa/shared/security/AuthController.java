package com.fran.ppa.shared.security;

import com.fran.ppa.shared.security.AuthService.LoginResponse;
import com.fran.ppa.shared.validation.MaxUtf8Bytes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "Login con usuario y contraseña; devuelve JWT HS256 de 1 hora",
            description = "Los intentos fallidos se limitan por IP y por usuario: al superarlo responde 429 con Retry-After.")
    public LoginResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest request) {
        // Tras el proxy de Render, getRemoteAddr() es la IP real del cliente (server.forward-headers-strategy=native).
        return authService.login(req.username(), req.password(), request.getRemoteAddr());
    }

    /** bcrypt solo usa los 72 primeros bytes de la contraseña: se limita por bytes UTF-8, no por caracteres. */
    static final int PASSWORD_MAX_BYTES = 72;
    static final int USERNAME_MAX_CHARS = 64;

    record LoginRequest(
            @NotBlank @Size(max = USERNAME_MAX_CHARS, message = "no puede superar {max} caracteres") String username,
            @NotBlank @MaxUtf8Bytes(PASSWORD_MAX_BYTES) String password) {}
}
