package com.nexjob.platform.service.impl;

import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.service.FileStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageServiceImpl implements FileStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> ALLOWED_SUBDIRS = Set.of(
            "providers", "services", "bookings", "users", "payments", "payment-proofs", "evidences", "kyc", "disputes", "chat"
    );
    private static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;

    @Value("${app.uploads.dir}")
    private String uploadsDir;

    @Override
    public String store(MultipartFile file, String subdir) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("El archivo esta vacio");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new BusinessException("El archivo excede el tamano maximo permitido (5MB)");
        }
        if (subdir == null || !ALLOWED_SUBDIRS.contains(subdir)) {
            throw new BusinessException("Directorio de destino no permitido");
        }

        String original = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "");
        String extension = extensionOf(original);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException("Formato de imagen no permitido. Usa: " + String.join(", ", ALLOWED_EXTENSIONS));
        }

        validateMagicBytes(file, extension);

        try {
            Path baseDir = Path.of(uploadsDir).toAbsolutePath().normalize();
            Path targetDir = baseDir.resolve(subdir).normalize();
            if (!targetDir.startsWith(baseDir)) {
                throw new BusinessException("Ruta de almacenamiento invalida");
            }
            Files.createDirectories(targetDir);

            String filename = UUID.randomUUID() + "." + extension;
            Path targetPath = targetDir.resolve(filename).normalize();
            if (!targetPath.startsWith(targetDir)) {
                throw new BusinessException("Nombre de archivo invalido");
            }

            try (InputStream in = file.getInputStream()) {
                Files.copy(in, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
            return "/uploads/" + subdir + "/" + filename;
        } catch (IOException e) {
            throw new BusinessException("No se pudo guardar el archivo");
        }
    }

    /**
     * Verifica la firma binaria real (magic bytes) del archivo para impedir que se suban
     * scripts (HTML/SVG/PHP) o ejecutables renombrados con extension de imagen.
     */
    private void validateMagicBytes(MultipartFile file, String extension) {
        byte[] header = new byte[12];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.read(header);
        } catch (IOException e) {
            throw new BusinessException("No se pudo leer el contenido del archivo");
        }

        if (read < 12) {
            throw new BusinessException("El archivo no es una imagen valida o esta danado");
        }

        boolean valid = switch (extension) {
            case "jpg", "jpeg" -> (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xFF) == 0xD8
                    && (header[2] & 0xFF) == 0xFF;
            case "png" -> (header[0] & 0xFF) == 0x89
                    && header[1] == 0x50 // P
                    && header[2] == 0x4E // N
                    && header[3] == 0x47 // G
                    && header[4] == 0x0D
                    && header[5] == 0x0A
                    && header[6] == 0x1A
                    && header[7] == 0x0A;
            case "webp" -> header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
            default -> false;
        };

        if (!valid) {
            throw new BusinessException("El contenido del archivo no corresponde a una imagen " + extension.toUpperCase() + " valida");
        }
    }

    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase();
    }
}
