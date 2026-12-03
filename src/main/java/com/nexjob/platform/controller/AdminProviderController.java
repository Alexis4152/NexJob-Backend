package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.PageResponse;
import com.nexjob.platform.dto.request.KycReviewRequest;
import com.nexjob.platform.dto.request.StatusToggleRequest;
import com.nexjob.platform.dto.response.ProviderSelfResponse;
import com.nexjob.platform.service.ProviderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/providers")
@RequiredArgsConstructor
public class AdminProviderController {

    private final ProviderService providerService;

    @GetMapping
    public ApiResponse<PageResponse<ProviderSelfResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.of(providerService.adminList(q, PageRequest.of(page, size))));
    }

    @PostMapping("/{id}/kyc-review")
    public ApiResponse<ProviderSelfResponse> reviewKyc(@PathVariable Long id, @Valid @RequestBody KycReviewRequest request) {
        String msg = Boolean.TRUE.equals(request.approved())
                ? "Expediente KYC aprobado e identidad verificada"
                : "Expediente KYC rechazado y notificado al prestador";
        return ApiResponse.ok(providerService.adminReviewKyc(id, request), msg);
    }

    @PatchMapping("/{id}/verified")
    public ApiResponse<ProviderSelfResponse> setVerified(@PathVariable Long id, @Valid @RequestBody StatusToggleRequest request) {
        return ApiResponse.ok(providerService.adminSetVerified(id, request.getValue()), "Identidad actualizada");
    }

    @PatchMapping("/{id}/email-verified")
    public ApiResponse<ProviderSelfResponse> setEmailVerified(@PathVariable Long id, @Valid @RequestBody StatusToggleRequest request) {
        return ApiResponse.ok(providerService.adminSetEmailVerified(id, request.getValue()), "Correo actualizado");
    }

    @PatchMapping("/{id}/phone-verified")
    public ApiResponse<ProviderSelfResponse> setPhoneVerified(@PathVariable Long id, @Valid @RequestBody StatusToggleRequest request) {
        return ApiResponse.ok(providerService.adminSetPhoneVerified(id, request.getValue()), "Telefono actualizado");
    }

    @PatchMapping("/{id}/profile-complete")
    public ApiResponse<ProviderSelfResponse> setProfileComplete(@PathVariable Long id, @Valid @RequestBody StatusToggleRequest request) {
        return ApiResponse.ok(providerService.adminSetProfileComplete(id, request.getValue()), "Perfil actualizado");
    }
}
