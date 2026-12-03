package com.nexjob.platform.controller;

import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.security.KycUrlSigner;
import com.nexjob.platform.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * Sirve de forma protegida los comprobantes de pago ({@code /uploads/payment-proofs/**}) y
 * evidencias de disputas ({@code /uploads/disputes/**}), exigiendo firma HMAC temporal valida o
 * sesion de administrador.
 */
@RestController
@RequiredArgsConstructor
public class PrivateUploadController {

    private static final Set<String> ALLOWED_SCOPES = Set.of("payment-proofs", "disputes");

    @Value("${app.uploads.dir}")
    private String uploadsDir;

    private final KycUrlSigner urlSigner;

    @GetMapping("/uploads/{scope:payment-proofs|disputes}/{filename:.+}")
    public ResponseEntity<Resource> getPrivateUpload(
            @PathVariable String scope,
            @PathVariable String filename,
            @RequestParam(required = false) Long exp,
            @RequestParam(required = false) String sig) {

        if (!ALLOWED_SCOPES.contains(scope)
                || filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }

        boolean authorized = urlSigner.verifyScoped(scope, filename, exp, sig) || isAdminSession();
        if (!authorized) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Path scopeDir = Path.of(uploadsDir, scope).toAbsolutePath().normalize();
        Path filePath = scopeDir.resolve(filename).normalize();
        if (!filePath.startsWith(scopeDir) || !Files.isRegularFile(filePath)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        MediaType mediaType = resolveMediaType(filename);
        Resource resource = new FileSystemResource(filePath);

        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore().mustRevalidate().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }

    private boolean isAdminSession() {
        User currentUser = SecurityUtils.getCurrentUserOrNull();
        return currentUser != null
                && currentUser.getRole() != null
                && currentUser.getRole().getName() == RoleName.ADMIN;
    }

    private MediaType resolveMediaType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }
}
