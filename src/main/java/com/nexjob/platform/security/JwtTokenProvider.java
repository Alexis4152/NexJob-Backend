package com.nexjob.platform.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Genera y valida los JWT usados para autenticar la API (JJWT 0.12.x). Firma HMAC-SHA256,
 * subject = email del usuario (lo que {@link JwtAuthFilter} usa para recuperarlo en cada request).
 */
@Component
public class JwtTokenProvider {

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expiration}")
    private long expiration;

    /**
     * Ventana de gracia en segundos (por defecto 15 minutos) permitida unicamente para el
     * endpoint {@code POST /api/auth/refresh}, de modo que el interceptor de silent refresh del
     * frontend pueda renovar un token que acaba de expirar mientras el usuario llenaba un formulario.
     */
    @Value("${app.jwt.refresh-grace-seconds:900}")
    private long refreshGraceSeconds;

    public long getExpirationMs() {
        return expiration;
    }

    public String generateToken(UserDetails userDetails) {
        Date now = new Date();
        return Jwts.builder()
                .subject(userDetails.getUsername())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiration))
                .signWith(signingKey(), Jwts.SIG.HS256)
                .compact();
    }

    public String getEmailFromToken(String token) {
        return parseClaims(token, 0).getSubject();
    }

    public String getEmailFromTokenForRefresh(String token) {
        return parseClaims(token, refreshGraceSeconds).getSubject();
    }

    public boolean validateToken(String token) {
        try {
            parseClaims(token, 0);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public boolean validateTokenForRefresh(String token) {
        try {
            parseClaims(token, refreshGraceSeconds);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    private Claims parseClaims(String token, long allowedClockSkewSeconds) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .clockSkewSeconds(allowedClockSkewSeconds)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
