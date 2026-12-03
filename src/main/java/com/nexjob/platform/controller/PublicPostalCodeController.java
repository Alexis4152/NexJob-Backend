package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.response.PostalCodeInfoResponse;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.service.PostalCodeLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consulta publica de codigos postales de Mexico (SEPOMEX/GeoNames) para poblar
 * dinamicamente el Combo Box de Ciudad y colonias en los formularios de solicitud.
 */
@RestController
@RequestMapping("/api/public/postal-codes")
@RequiredArgsConstructor
public class PublicPostalCodeController {

    private final PostalCodeLookupService postalCodeLookupService;

    @GetMapping("/{code}")
    public ApiResponse<PostalCodeInfoResponse> lookup(@PathVariable String code) {
        PostalCodeInfoResponse info = postalCodeLookupService.lookupDetails(code)
                .orElseThrow(() -> new ResourceNotFoundException("Codigo postal no encontrado en el catalogo: " + code));
        return ApiResponse.ok(info);
    }
}
