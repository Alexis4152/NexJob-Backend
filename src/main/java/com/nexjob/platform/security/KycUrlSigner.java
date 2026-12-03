package com.nexjob.platform.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Genera y valida URLs pre-firmadas con HMAC-SHA256 y tiempo de expiracion para proteger
 * documentos sensibles de identidad (KYC: INE y comprobante de domicilio), evitando que
 * queden expuestos publicamente en {@code /uploads/kyc/**}.
 */
@Component
public class KycUrlSigner {

    private static final String HMAC_ALGO = "HmacSHA256";
    private static final String KYC_PREFIX = "/uploads/kyc/";
    private static final java.util.List<String> PRIVATE_SCOPES = java.util.List.of("kyc", "payment-proofs", "disputes");
    private static final long DEFAULT_TTL_SECONDS = 30 * 60; // 30 minutos

    @Value("${app.jwt.secret}")
    private String secret;

    /**
     * Si la ruta corresponde a un documento privado ({@code /uploads/kyc/},
     * {@code /uploads/payment-proofs/} o {@code /uploads/disputes/}), le anade parametros de
     * expiracion y firma HMAC-SHA256. Si es nula o externa, la devuelve intacta.
     */
    public String signUrlIfNeeded(String storedUrl) {
        return signPrivateUrlIfNeeded(storedUrl);
    }

    public String signPrivateUrlIfNeeded(String storedUrl) {
        if (storedUrl == null || storedUrl.isBlank()) {
            return storedUrl;
        }
        for (String scope : PRIVATE_SCOPES) {
            String prefix = "/uploads/" + scope + "/";
            int idx = storedUrl.indexOf(prefix);
            if (idx >= 0) {
                String filename = storedUrl.substring(idx + prefix.length());
                int queryIdx = filename.indexOf('?');
                if (queryIdx >= 0) {
                    filename = filename.substring(0, queryIdx);
                }
                if (filename.isBlank() || filename.contains("/")) {
                    return storedUrl;
                }
                long exp = Instant.now().getEpochSecond() + DEFAULT_TTL_SECONDS;
                String sig = "kyc".equals(scope)
                        ? computeHmac(filename, exp)
                        : computeScopedHmac(scope, filename, exp);
                String basePath = storedUrl.substring(0, idx + prefix.length()) + filename;
                return basePath + "?exp=" + exp + "&sig=" + sig;
            }
        }
        return storedUrl;
    }

    public boolean verify(String filename, Long exp, String sig) {
        if (filename == null || filename.isBlank() || exp == null || sig == null || sig.isBlank()) {
            return false;
        }
        if (Instant.now().getEpochSecond() > exp) {
            return false;
        }
        String expected = computeHmac(filename, exp);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                sig.getBytes(StandardCharsets.UTF_8)
        );
    }

    public boolean verifyScoped(String scope, String filename, Long exp, String sig) {
        if ("kyc".equals(scope)) {
            return verify(filename, exp, sig);
        }
        if (scope == null || !PRIVATE_SCOPES.contains(scope)
                || filename == null || filename.isBlank() || exp == null || sig == null || sig.isBlank()) {
            return false;
        }
        if (Instant.now().getEpochSecond() > exp) {
            return false;
        }
        String expected = computeScopedHmac(scope, filename, exp);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                sig.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String computeScopedHmac(String scope, String filename, long exp) {
        return computeHmac(scope + ":" + filename, exp);
    }

    private String computeHmac(String filename, long exp) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            SecretKeySpec keySpec = new SecretKeySpec(
                    ("NEXJOB-KYC-SIGN:" + secret).getBytes(StandardCharsets.UTF_8),
                    HMAC_ALGO
            );
            mac.init(keySpec);
            byte[] raw = mac.doFinal((filename + ":" + exp).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("No se pudo inicializar HMAC-SHA256 para firmado KYC", e);
        }
    }
}
