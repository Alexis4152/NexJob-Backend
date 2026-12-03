package com.nexjob.platform.service;

import com.nexjob.platform.entity.RefreshToken;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Administra el ciclo de vida de {@link RefreshToken}: emision opaca, rotacion en cada
 * {@code /api/auth/refresh}, revocacion en {@code /api/auth/logout} y deteccion de reuso.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public record IssuedRefreshToken(String rawToken, User user, LocalDateTime expiresAt) {}

    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${app.jwt.refresh-expiration-days:7}")
    private long refreshExpirationDays = 7L;

    @Transactional
    public IssuedRefreshToken issueForUser(User user, String userAgent, String ipAddress) {
        String raw = generateOpaqueToken();
        String hash = sha256(raw);
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(Math.max(1L, refreshExpirationDays));

        RefreshToken entity = RefreshToken.builder()
                .user(user)
                .familyId(UUID.randomUUID().toString())
                .tokenHash(hash)
                .expiresAt(expiresAt)
                .userAgent(truncate(userAgent, 255))
                .ipAddress(truncate(ipAddress, 64))
                .build();
        refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(raw, user, expiresAt);
    }

    /**
     * Valida y rota un refresh token existente. Si el token ya estaba revocado (posible robo o
     * replay attack), revoca de inmediato toda la familia de tokens de esa sesion.
     */
    @Transactional
    public IssuedRefreshToken rotate(String rawToken, String userAgent, String ipAddress) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BusinessException("Refresh token ausente o invalido");
        }
        String hash = sha256(rawToken.trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException("Sesion de renovacion invalida o expirada"));

        LocalDateTime now = LocalDateTime.now();
        if (existing.isRevoked()) {
            log.warn("Reutilizacion de refresh token revocado detectada para familia={}, userId={}. Revocando familia completa.",
                    existing.getFamilyId(), existing.getUser().getId());
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            throw new BusinessException("Sesion revocada por seguridad. Inicia sesion nuevamente.");
        }
        if (existing.isExpired()) {
            existing.setRevokedAt(now);
            refreshTokenRepository.save(existing);
            throw new BusinessException("Tu sesion expiro. Inicia sesion nuevamente.");
        }
        User user = existing.getUser();
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            refreshTokenRepository.revokeAllForUser(user.getId(), now);
            throw new BusinessException("La cuenta esta desactivada");
        }

        String nextRaw = generateOpaqueToken();
        String nextHash = sha256(nextRaw);
        LocalDateTime nextExpires = now.plusDays(Math.max(1L, refreshExpirationDays));

        existing.setRevokedAt(now);
        existing.setReplacedByHash(nextHash);
        refreshTokenRepository.save(existing);

        RefreshToken replacement = RefreshToken.builder()
                .user(user)
                .familyId(existing.getFamilyId())
                .tokenHash(nextHash)
                .expiresAt(nextExpires)
                .userAgent(truncate(userAgent, 255))
                .ipAddress(truncate(ipAddress, 64))
                .build();
        refreshTokenRepository.save(replacement);

        return new IssuedRefreshToken(nextRaw, user, nextExpires);
    }

    @Transactional
    public void revokeByRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(sha256(rawToken.trim())).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevokedAt(LocalDateTime.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    public static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private static String generateOpaqueToken() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
