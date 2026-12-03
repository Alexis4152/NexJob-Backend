package com.nexjob.platform.controller;

import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.repository.ProviderProfileRepository;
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

/**
 * Sirve de forma protegida los documentos de identidad KYC ({@code /uploads/kyc/**}).
 * Exige una firma HMAC temporal vigente ({@code ?exp=...&sig=...}) o bien una sesion JWT
 * activa perteneciente a un Administrador o al Prestador propietario del documento.
 */
@RestController
@RequiredArgsConstructor
public class KycDocumentController {

    @Value("${app.uploads.dir}")
    private String uploadsDir;

    private final KycUrlSigner kycUrlSigner;
    private final ProviderProfileRepository providerProfileRepository;

    @GetMapping("/uploads/kyc/{filename:.+}")
    public ResponseEntity<Resource> getKycDocument(
            @PathVariable String filename,
            @RequestParam(required = false) Long exp,
            @RequestParam(required = false) String sig) {

        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }

        boolean authorized = kycUrlSigner.verify(filename, exp, sig) || isAuthorizedBySession(filename);
        if (!authorized) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Path kycDir = Path.of(uploadsDir, "kyc").toAbsolutePath().normalize();
        Path filePath = kycDir.resolve(filename).normalize();
        if (!filePath.startsWith(kycDir) || !Files.isRegularFile(filePath)) {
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

    private boolean isAuthorizedBySession(String filename) {
        User currentUser = SecurityUtils.getCurrentUserOrNull();
        if (currentUser == null || currentUser.getRole() == null) {
            return false;
        }
        if (currentUser.getRole().getName() == RoleName.ADMIN) {
            return true;
        }
        if (currentUser.getRole().getName() == RoleName.PROVIDER) {
            String targetSuffix = "/uploads/kyc/" + filename;
            return providerProfileRepository.findByUser_Id(currentUser.getId())
                    .map(p -> matchesPath(p.getIneFrontUrl(), targetSuffix)
                            || matchesPath(p.getIneBackUrl(), targetSuffix)
                            || matchesPath(p.getAddressProofUrl(), targetSuffix))
                    .orElse(false);
        }
        return false;
    }

    private boolean matchesPath(String storedUrl, String targetSuffix) {
        return storedUrl != null && (storedUrl.equals(targetSuffix) || storedUrl.endsWith(targetSuffix));
    }

    private MediaType resolveMediaType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (lower.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        }
        return MediaType.IMAGE_JPEG;
    }
}
