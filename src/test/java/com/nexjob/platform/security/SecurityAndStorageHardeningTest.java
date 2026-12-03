package com.nexjob.platform.security;

import com.nexjob.platform.entity.Role;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.service.impl.FileStorageServiceImpl;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class SecurityAndStorageHardeningTest {

    @TempDir
    Path tempUploadsDir;

    @Test
    @DisplayName("FileStorageServiceImpl acepta un PNG real verificando magic bytes y rechaza un script renombrado a .jpg")
    void fileStorage_shouldValidateMagicBytesAndPreventPolyglotUploads() {
        FileStorageServiceImpl storage = new FileStorageServiceImpl();
        ReflectionTestUtils.setField(storage, "uploadsDir", tempUploadsDir.toString());

        // Magic bytes reales de PNG (89 50 4E 47 0D 0A 1A 0A + 4 bytes extra)
        byte[] validPngBytes = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
        };
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "evidencia.png", "image/png", validPngBytes
        );

        String storedUrl = storage.store(validPng, "evidences");
        assertThat(storedUrl).startsWith("/uploads/evidences/").endsWith(".png");

        // Intento malicioso: script HTML/JS renombrado a .jpg
        MockMultipartFile fakeJpg = new MockMultipartFile(
                "file",
                "exploit.jpg",
                "image/jpeg",
                "<script>alert('xss')</script>".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> storage.store(fakeJpg, "services"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("El contenido del archivo no corresponde a una imagen JPG valida");
    }

    @Test
    @DisplayName("KycUrlSigner firma rutas /uploads/kyc/ y rechaza firmas alteradas o expiradas")
    void kycUrlSigner_shouldSignAndVerifyHmacCorrectly() {
        KycUrlSigner signer = new KycUrlSigner();
        ReflectionTestUtils.setField(signer, "secret", "test-secret-key-for-hmac-signing-2026");

        String signed = signer.signUrlIfNeeded("/uploads/kyc/doc-ine-123.jpg");
        assertThat(signed).startsWith("/uploads/kyc/doc-ine-123.jpg?exp=").contains("&sig=");

        String query = signed.substring(signed.indexOf('?') + 1);
        String[] parts = query.split("&");
        long exp = Long.parseLong(parts[0].substring(4));
        String sig = parts[1].substring(4);

        assertThat(signer.verify("doc-ine-123.jpg", exp, sig)).isTrue();
        // Si cambia el nombre del archivo o la firma, debe rechazarse
        assertThat(signer.verify("otro-archivo.jpg", exp, sig)).isFalse();
        assertThat(signer.verify("doc-ine-123.jpg", exp, sig + "a")).isFalse();
        // Si ya expiro, debe rechazarse
        assertThat(signer.verify("doc-ine-123.jpg", Instant.now().getEpochSecond() - 10, sig)).isFalse();
    }

    @Test
    @DisplayName("SmtpPasswordCryptoConverter cifra y descifra con AES-256-GCM y soporta valores heredados")
    void smtpPasswordConverter_shouldEncryptAndDecryptRoundTrip() {
        SmtpPasswordCryptoConverter converter = new SmtpPasswordCryptoConverter();
        ReflectionTestUtils.setField(converter, "rawSecret", "test-master-secret-2026");

        String encrypted = converter.convertToDatabaseColumn("MiPasswordSmtpSecreto!");
        assertThat(encrypted)
                .startsWith("ENC:v1:")
                .doesNotContain("MiPasswordSmtpSecreto!");

        String decrypted = converter.convertToEntityAttribute(encrypted);
        assertThat(decrypted).isEqualTo("MiPasswordSmtpSecreto!");

        // Retrocompatibilidad con texto plano existente en BD
        assertThat(converter.convertToEntityAttribute("legacyPlainPassword")).isEqualTo("legacyPlainPassword");
    }

    @Test
    @DisplayName("JwtTokenProvider (JJWT 0.12.x) y JwtAuthFilter: genera token valido y lo extrae desde cookie HttpOnly o header Bearer")
    void jwtTokenProviderAndFilter_shouldSupportJjwt012AndHttpOnlyCookie() {
        JwtTokenProvider tokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokenProvider, "secret", "nexjob-test-secret-key-with-at-least-32-bytes-2026");
        ReflectionTestUtils.setField(tokenProvider, "expiration", 3600000L);
        ReflectionTestUtils.setField(tokenProvider, "refreshGraceSeconds", 900L);

        User user = User.builder()
                .id(1L)
                .email("seguridad@nexjob.mx")
                .role(Role.builder().id(1L).name(RoleName.CLIENT).build())
                .build();

        String jwt = tokenProvider.generateToken(user);
        assertThat(tokenProvider.validateToken(jwt)).isTrue();
        assertThat(tokenProvider.getEmailFromToken(jwt)).isEqualTo("seguridad@nexjob.mx");

        JwtAuthFilter filter = new JwtAuthFilter(tokenProvider, mock(CustomUserDetailsService.class));

        // 1) Extraccion desde Cookie HttpOnly (navegador)
        MockHttpServletRequest cookieReq = new MockHttpServletRequest();
        cookieReq.setCookies(new Cookie(JwtAuthFilter.JWT_COOKIE_NAME, jwt));
        assertThat(filter.extractToken(cookieReq)).isEqualTo(jwt);

        // 2) Extraccion desde Authorization: Bearer (API / clientes moviles)
        MockHttpServletRequest bearerReq = new MockHttpServletRequest();
        bearerReq.addHeader("Authorization", "Bearer " + jwt);
        assertThat(filter.extractToken(bearerReq)).isEqualTo(jwt);
    }
}
