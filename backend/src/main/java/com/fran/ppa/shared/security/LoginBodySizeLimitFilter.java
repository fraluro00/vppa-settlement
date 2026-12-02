package com.fran.ppa.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * El login es público y Jackson lee el cuerpo entero antes de validarlo: sin tope, cualquiera podría enviar
 * megabytes sin autenticarse. Un login legítimo ocupa unas decenas de bytes, así que se rechaza con 413 lo que
 * pase de {@link #MAX_BODY_BYTES}, tenga o no cabecera Content-Length (con chunked no la hay). Se lee como
 * mucho un byte más que el tope y el resto no se toca.
 */
class LoginBodySizeLimitFilter extends OncePerRequestFilter {

    static final int MAX_BODY_BYTES = 4 * 1024;
    static final String LOGIN_PATH = "/api/v1/auth/login";

    /**
     * Mismo tipo de matcher que usa SecurityConfig: compara la ruta decodificada. Con {@code getRequestURI()}
     * (sin decodificar) {@code /api/v1/auth/%6cogin} no coincidía con el filtro pero MVC la enrutaba al login,
     * y un cuerpo grande se saltaba el tope.
     */
    private static final RequestMatcher LOGIN = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, LOGIN_PATH);

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !LOGIN.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            tooLarge(response);
            return;
        }
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            tooLarge(response);
            return;
        }
        chain.doFilter(new BufferedBodyRequest(request, body), response);
    }

    private static void tooLarge(HttpServletResponse response) throws IOException {
        SecurityConfig.writeProblemDetail(response, HttpStatus.CONTENT_TOO_LARGE,
                "El cuerpo de la petición no puede superar " + MAX_BODY_BYTES + " bytes.");
    }

    /** La petición con el cuerpo ya leído, para que el controlador lo lea de nuevo. */
    private static final class BufferedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        BufferedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            var in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return in.read(); }
                @Override public int read(byte[] b, int off, int len) { return in.read(b, off, len); }
                @Override public boolean isFinished() { return in.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException(); }
            };
        }

        /**
         * No se delega en el original: el filtro ya consumió su flujo y el contenedor no permite pedir el
         * lector después de haber pedido el flujo.
         */
        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), requestCharset()));
        }

        /** El charset de la petición; UTF-8 si falta o si su nombre no es válido, en vez de fallar. */
        private Charset requestCharset() {
            var name = getCharacterEncoding();
            if (name != null) {
                try {
                    return Charset.forName(name);
                } catch (IllegalArgumentException e) {
                    // IllegalCharsetNameException y UnsupportedCharsetException: se usa el de por defecto.
                }
            }
            return StandardCharsets.UTF_8;
        }

        @Override public int getContentLength() { return body.length; }
        @Override public long getContentLengthLong() { return body.length; }
    }
}
