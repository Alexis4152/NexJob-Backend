package com.nexjob.platform.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.File;
import java.io.IOException;

/**
 * Expone {@code app.uploads.dir} (fotos de perfil, de servicios y evidencias) como estatico en
 * {@code /uploads/**}, bloqueando explicitamente el subdirectorio {@code kyc/} para que los
 * documentos de identidad solo puedan servirse a traves de {@code KycDocumentController}.
 */
@Configuration
public class StaticResourceConfig implements WebMvcConfigurer {

    @Value("${app.uploads.dir}")
    private String uploadsDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = "file:" + new File(uploadsDir).getAbsolutePath() + File.separator;
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location)
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        String normalized = resourcePath.replace('\\', '/').toLowerCase();
                        if (isProtectedSubdir(normalized, "kyc")
                                || isProtectedSubdir(normalized, "payment-proofs")
                                || isProtectedSubdir(normalized, "disputes")) {
                            return null;
                        }
                        return super.getResource(resourcePath, location);
                    }

                    private boolean isProtectedSubdir(String normalizedPath, String dir) {
                        return normalizedPath.startsWith(dir + "/")
                                || normalizedPath.equals(dir)
                                || normalizedPath.contains("/" + dir + "/");
                    }
                });
    }
}
