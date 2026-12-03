package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.request.ProviderQuoteCatalogItemRequest;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogBundleResponse;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogItemResponse;
import com.nexjob.platform.service.ProviderQuoteCatalogService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Catalogo de conceptos frecuentes y Kits pre-armados por categoria para agilizar el armado
 * de cotizaciones por parte del prestador (ej. electricista, plomero, carpintero).
 */
@RestController
@RequestMapping("/api/provider/quote-catalog")
@RequiredArgsConstructor
public class ProviderQuoteCatalogController {

    private final ProviderQuoteCatalogService quoteCatalogService;

    @GetMapping
    public ApiResponse<ProviderQuoteCatalogBundleResponse> getCatalog(
            @RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(quoteCatalogService.getCatalogBundle(categoryId));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProviderQuoteCatalogItemResponse>> createItem(
            @Valid @RequestBody ProviderQuoteCatalogItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(quoteCatalogService.createPersonalItem(request),
                        "Concepto guardado en tu catalogo frecuente"));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteItem(@PathVariable Long id) {
        quoteCatalogService.deletePersonalItem(id);
        return ApiResponse.ok(null, "Concepto eliminado de tu catalogo frecuente");
    }
}
