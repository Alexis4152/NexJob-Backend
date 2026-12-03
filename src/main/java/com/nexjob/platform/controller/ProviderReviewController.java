package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.PageResponse;
import com.nexjob.platform.dto.request.ReviewReplyRequest;
import com.nexjob.platform.dto.response.ReviewResponse;
import com.nexjob.platform.service.ProviderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

/** Resenas recibidas por el prestador autenticado, consultables por servicio y con derecho de replica publica. */
@RestController
@RequestMapping("/api/provider/reviews")
@RequiredArgsConstructor
public class ProviderReviewController {

    private final ProviderService providerService;

    @GetMapping
    public ApiResponse<PageResponse<ReviewResponse>> list(
            @RequestParam(required = false) Long serviceId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = providerService.getMyReviews(serviceId, PageRequest.of(page, size));
        return ApiResponse.ok(PageResponse.of(result));
    }

    @PostMapping("/{id}/reply")
    public ApiResponse<ReviewResponse> reply(
            @PathVariable Long id,
            @Valid @RequestBody ReviewReplyRequest request) {
        return ApiResponse.ok(providerService.replyToReview(id, request), "Respuesta publicada en la resena");
    }
}
