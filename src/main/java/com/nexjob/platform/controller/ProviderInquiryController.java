package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.request.ProviderInquiryCreateRequest;
import com.nexjob.platform.dto.request.ProviderInquiryReplyRequest;
import com.nexjob.platform.dto.response.ProviderInquiryResponse;
import com.nexjob.platform.service.ProviderInquiryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Consultas previas a la contratacion entre clientes autenticados y prestadores.
 */
@RestController
@RequiredArgsConstructor
public class ProviderInquiryController {

    private final ProviderInquiryService inquiryService;

    @PostMapping("/api/providers/{providerId}/inquiries")
    public ResponseEntity<ApiResponse<ProviderInquiryResponse>> askProvider(
            @PathVariable Long providerId,
            @Valid @RequestBody ProviderInquiryCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(inquiryService.askProvider(providerId, request), "Consulta enviada al prestador"));
    }

    @GetMapping("/api/providers/{providerId}/inquiries/mine")
    public ApiResponse<List<ProviderInquiryResponse>> myInquiries(@PathVariable Long providerId) {
        return ApiResponse.ok(inquiryService.getMyInquiriesWithProvider(providerId));
    }

    @GetMapping("/api/provider/inquiries")
    public ApiResponse<List<ProviderInquiryResponse>> providerInbox() {
        return ApiResponse.ok(inquiryService.getProviderInbox());
    }

    @PostMapping("/api/provider/inquiries/{id}/reply")
    public ApiResponse<ProviderInquiryResponse> replyInquiry(
            @PathVariable Long id,
            @Valid @RequestBody ProviderInquiryReplyRequest request) {
        return ApiResponse.ok(inquiryService.replyInquiry(id, request), "Respuesta enviada al cliente");
    }
}
